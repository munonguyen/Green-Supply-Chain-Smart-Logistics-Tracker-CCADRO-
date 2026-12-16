package com.ccadro.notification.service;

import java.util.*;
import java.util.concurrent.TimeUnit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.configuration.EmailProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BusinessEmailService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionalEmailService email;
    private final EmailProperties properties;
    private final PlatformTransactionManager transactions;
    private final com.ccadro.messaging.JdbcRelayQueue queue;

    private static final String JOBS =
            """
SELECT * FROM (
  SELECT id,'BUSINESS' AS kind,event_type,aggregate_reference,recipient_email,status,attempts,provider_message_id,last_error,created_at,sent_at FROM business_email_inbox
  UNION ALL
  SELECT i.id,'CONTRACT','CONTRACT_INVITATION',m.contract_number,m.recipient_email,i.status,i.attempts,i.provider_message_id,i.last_error,i.created_at,i.sent_at
    FROM contract_mail_inbox i JOIN contract_mail_outbox m USING(id)
  UNION ALL
  SELECT event_id,'PAYMENT','PAYMENT_RECEIPT',transaction_code,recipient_email,status,attempts,provider_message_id,last_error,created_at,accepted_at FROM payment_email_inbox
) jobs
""";

    @Value("${ccadro.business-email.topic:ccadro.business.email.v1}")
    private String topic;

    @Value("${ccadro.business-email.enabled:true}")
    private boolean enabled;

    @Value("${ccadro.contract.portal-url:}")
    private String portal;

    @Value("${ccadro.business-email.max-attempts:10}")
    private int maxAttempts;

    @Value("${ccadro.business-email.retry-seconds:60}")
    private int retrySeconds;

    @Value("${ccadro.business-email.processing-timeout-seconds:120}")
    private int processingTimeout;

    @Scheduled(fixedDelayString = "${ccadro.business-email.poll-ms:5000}")
    public void publish() {
        if (!enabled) return;
        for (var claim : queue.claim(com.ccadro.messaging.JdbcRelayQueue.Queue.BUSINESS)) {
            var row = claim.row();
            try (var trace = traces == null
                    ? null
                    : traces.resume((String) row.get("traceparent"), "outbox.business_email.publish")) {
                var event = new LinkedHashMap<String, Object>();
                event.put("traceparent", row.get("traceparent"));
                event.put("id", row.get("id").toString());
                event.put("eventType", row.get("event_type"));
                event.put("reference", row.get("aggregate_reference"));
                event.put("recipientEmail", row.get("recipient_email"));
                event.put("data", json.readTree(row.get("payload_json").toString()));
                String encoded = json.writeValueAsString(event);
                com.ccadro.messaging.KafkaPayloadLimit.verify(encoded);
                kafka.send(topic, row.get("aggregate_reference").toString(), encoded)
                        .get(5, TimeUnit.SECONDS);
                queue.complete(claim, () -> {});
            } catch (Exception e) {
                queue.fail(
                        claim,
                        e instanceof com.ccadro.observability.PermanentMessageException ? 1 : maxAttempts,
                        retrySeconds,
                        e instanceof com.ccadro.observability.PermanentMessageException
                                ? e.getMessage()
                                : "Kafka publication unavailable");
            }
        }
    }

    @KafkaListener(
            containerFactory = "financialKafkaListenerContainerFactory",
            topics = "${ccadro.business-email.topic:ccadro.business.email.v1}",
            groupId = "${ccadro.business-email.group:business-email}",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
    @Transactional
    public void accept(String payload) throws Exception {
        JsonNode event = json.readTree(payload);
        UUID id = UUID.fromString(event.path("id").asText());
        if (!BusinessEmailTemplates.supports(event.path("eventType").asText())
                || event.path("recipientEmail").asText().isBlank()
                || event.path("reference").asText().isBlank()
                || !event.path("data").isObject()) throw new IllegalArgumentException("Invalid business email event");
        jdbc.update(
                """
        INSERT INTO business_email_inbox (id,
                       event_type, aggregate_reference, recipient_email, payload_json)
        VALUES (?, ?, ?, ?, CAST(? AS JSON)) ON DUPLICATE KEY
        UPDATE id=business_email_inbox.id
        """,
                id,
                event.path("eventType").asText(),
                event.path("reference").asText(),
                event.path("recipientEmail").asText(),
                payload);
    }

    @Scheduled(fixedDelayString = "${ccadro.business-email.poll-ms:5000}")
    public void deliver() {
        jdbc.update(
                """
UPDATE business_email_inbox
SET status = 'REVIEW_REQUIRED', last_error = 'Interrupted delivery; check provider before retry'
WHERE status = 'PROCESSING'
  AND processing_started_at < CURRENT_TIMESTAMP() - INTERVAL ? SECOND
""",
                processingTimeout);
        if (!enabled || !email.isLiveProviderConfigured() || !portalConfigured()) return;
        // Commit the claim before calling the provider. A crashed delivery remains reviewable.
        var rows = new TransactionTemplate(transactions).execute(status -> {
            var pending = jdbc.queryForList("SELECT * FROM business_email_inbox WHERE status='PENDING' AND"
                    + " next_attempt_at<=now() ORDER BY created_at LIMIT 5 FOR UPDATE"
                    + " SKIP LOCKED");
            for (var row : pending)
                jdbc.update(
                        "UPDATE business_email_inbox SET"
                                + " status='PROCESSING',processing_started_at=now(),attempts=attempts+1"
                                + " WHERE id=?",
                        row.get("id"));
            return pending;
        });
        if (rows == null) return;
        for (var row : rows) {
            try (var trace =
                    traces == null ? null : traces.resume(parent(row.get("payload_json")), "email.business.deliver")) {
                com.ccadro.notification.dto.response.EmailDispatchResponse response;
                try {
                    var request = BusinessEmailTemplates.render(
                            json.readTree(row.get("payload_json").toString()), properties, portal);
                    response = email.sendEmail(request);
                } catch (Exception e) {
                    int attempts = ((Number) row.get("attempts")).intValue() + 1;
                    jdbc.update(
                            "UPDATE business_email_inbox SET status = ?, last_error = 'Email delivery failed',"
                                    + " next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND WHERE id = ? AND"
                                    + " status = 'PROCESSING'",
                            attempts >= maxAttempts ? "FAILED" : "PENDING",
                            retrySeconds,
                            row.get("id"));
                    continue;
                }
                // A failure persisting the acknowledgement must retain PROCESSING for review.
                if ("LIVE".equals(response.getMode()) && "SENT".equals(response.getStatus())) {
                    jdbc.update(
                            "UPDATE business_email_inbox SET"
                                    + " status='SENT',provider_message_id=?,sent_at=now(),last_error=NULL WHERE id=?"
                                    + " AND status='PROCESSING'",
                            response.getMessageId(),
                            row.get("id"));
                } else
                    jdbc.update(
                            "UPDATE business_email_inbox SET status='REVIEW_REQUIRED',last_error='Provider"
                                    + " acknowledgement requires review' WHERE id=? AND status='PROCESSING'",
                            row.get("id"));
            }
        }
    }

    private String parent(Object payload) {
        try {
            return json.readTree(payload.toString()).path("traceparent").asText(null);
        } catch (Exception error) {
            return null;
        } // The existing render validation handles a corrupt inbox payload.
    }

    public boolean deliveryConfigured() {
        return enabled && email.isLiveProviderConfigured() && portalConfigured();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> jobs(String scope) {
        admin(scope);
        return Map.of(
                "provider",
                email.getProviderStatus(),
                "portalConfigured",
                portalConfigured(),
                "jobs",
                jdbc.queryForList(JOBS + " ORDER BY created_at DESC,id DESC LIMIT 100"),
                "outbox",
                jdbc.queryForList("SELECT id,event_type,aggregate_reference,status,attempts,last_error,created_at FROM"
                        + " business_email_outbox WHERE status<>'PUBLISHED' ORDER BY created_at DESC LIMIT"
                        + " 100"));
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public com.ccadro.pagination.PageResult<Map<String, Object>> page(
            String scope, com.ccadro.pagination.PageInput input, String status, String kind) {
        admin(scope);
        String sql = JOBS + " WHERE 1=1";
        Map<String, Object> values = new HashMap<>();
        if (status != null && !status.isBlank()) {
            sql += " AND status=:status";
            values.put("status", status);
        }
        if (kind != null && !kind.isBlank()) {
            sql += " AND kind=:kind";
            values.put("kind", kind);
        }
        if (input.getQ() != null && !input.getQ().isBlank()) {
            sql += " AND UNACCENT_IMMUTABLE(LOWER(CONCAT(COALESCE(aggregate_reference, ''), ' ',"
                    + " recipient_email))) LIKE :search ESCAPE '!'";
            values.put(
                    "search",
                    "%"
                            + com.ccadro.pagination.JpaPages.escape(com.ccadro.pagination.JpaPages.normalize(
                                    input.getQ().strip()))
                            + "%");
        }
        return com.ccadro.pagination.JdbcPages.query(jdbc, sql, "created_at DESC,id DESC", values, input);
    }

    public Map<String, Object> configuration(String scope) {
        admin(scope);
        return Map.of(
                "provider",
                email.getProviderStatus(),
                "portalConfigured",
                portalConfigured(),
                "outboxCount",
                jdbc.queryForObject(
                        "SELECT count(*) FROM business_email_outbox WHERE status<>'PUBLISHED'", Long.class));
    }

    @Transactional
    public void retry(UUID id, String actor, String scope, Retry request) {
        admin(scope);
        if (request != null && request.kind() != null && !"BUSINESS".equals(request.kind())) {
            retryDocument(id, actor, request);
            return;
        }
        var rows = jdbc.queryForList("SELECT status FROM business_email_inbox WHERE id=? FOR UPDATE", id);
        if (rows.isEmpty()) {
            if (request == null
                    || request.evidenceReference() == null
                    || request.evidenceReference().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cần ghi lý do phát lại");
            String reason = request.evidenceReference().trim();
            if (queue.retryFailed(
                    com.ccadro.messaging.JdbcRelayQueue.Queue.BUSINESS,
                    id.toString(),
                    () -> jdbc.update(
                            "INSERT INTO relay_retry_audit(id,event_id,queue_name,actor,reason)" + " VALUES(?,?,?,?,?)",
                            UUID.randomUUID().toString(),
                            id.toString(),
                            "BUSINESS",
                            actor,
                            reason.substring(0, Math.min(500, reason.length()))))) return;
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!Set.of("FAILED", "REVIEW_REQUIRED").contains(rows.get(0).get("status"))
                || request == null
                || !request.providerChecked()
                || request.evidenceReference() == null
                || request.evidenceReference().isBlank())
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cần đối soát nhà cung cấp trước khi gửi lại email lỗi");
        jdbc.update(
                "INSERT INTO business_email_retry_audit(id,email_id,actor,evidence_reference) VALUES" + " (?,?,?,?)",
                UUID.randomUUID(),
                id,
                actor,
                request.evidenceReference());
        jdbc.update(
                "UPDATE business_email_inbox SET"
                        + " status='PENDING',attempts=0,next_attempt_at=now(),processing_started_at=NULL,last_error=NULL"
                        + " WHERE id=?",
                id);
    }

    private void retryDocument(UUID id, String actor, Retry request) {
        if (!Set.of("CONTRACT", "PAYMENT").contains(request.kind()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại email không hợp lệ");
        boolean payment = "PAYMENT".equals(request.kind());
        String table = payment ? "payment_email_inbox" : "contract_mail_inbox";
        String key = payment ? "event_id" : "id";
        var rows = jdbc.queryForList("SELECT status FROM " + table + " WHERE " + key + "=? FOR UPDATE", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!Set.of("FAILED", "REVIEW_REQUIRED").contains(rows.get(0).get("status"))
                || !request.providerChecked()
                || request.evidenceReference() == null
                || request.evidenceReference().isBlank())
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cần đối soát nhà cung cấp trước khi gửi lại email tài liệu");
        jdbc.update(
                "INSERT INTO document_email_retry_audit(id,email_kind,email_id,actor,evidence_reference)"
                        + " VALUES (?,?,?,?,?)",
                UUID.randomUUID(),
                request.kind(),
                id,
                actor,
                request.evidenceReference());
        jdbc.update(
                "UPDATE "
                        + table
                        + " SET status='PENDING',attempts=0,next_attempt_at=now(),processing_started_at=NULL,last_error=NULL"
                        + (payment
                                ? ",status_callback_pending=false,callback_claim_token=NULL,callback_claimed_at=NULL,callback_next_attempt_at=CURRENT_TIMESTAMP(6)"
                                : "")
                        + " WHERE "
                        + key
                        + "=?",
                id);
    }

    boolean portalConfigured() {
        try {
            var uri = java.net.URI.create(portal);
            return "https".equals(uri.getScheme()) && uri.getHost() != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static void admin(String scope) {
        if (scope == null || !Arrays.asList(scope.split("\s+")).contains("ROLE_ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public record Retry(boolean providerChecked, @NotBlank @Size(max = 2000) String evidenceReference, String kind) {
        public Retry(boolean providerChecked, String evidenceReference) {
            this(providerChecked, evidenceReference, "BUSINESS");
        }
    }
}
