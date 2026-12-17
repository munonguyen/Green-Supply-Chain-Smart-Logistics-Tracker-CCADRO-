package com.ccadro.notification.service;

import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.messaging.KafkaPayloadLimit;
import com.ccadro.notification.configuration.EmailProperties;
import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.repository.custom.BusinessEmailRepositoryCustom;
import com.ccadro.notification.repository.projection.EmailInbox;
import com.ccadro.observability.PermanentMessageException;
import com.ccadro.observability.TraceCarrier;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BusinessEmailService {
    private final BusinessEmailRepositoryCustom queries;

    @Autowired(required = false)
    private TraceCarrier traces;

    private final ObjectMapper json;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionalEmailService email;
    private final EmailProperties properties;
    private final PlatformTransactionManager transactions;
    private final JdbcRelayQueue queue;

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
        for (var claim : queue.claim(JdbcRelayQueue.Queue.BUSINESS)) {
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
                KafkaPayloadLimit.verify(encoded);
                kafka.send(topic, row.get("aggregate_reference").toString(), encoded)
                        .get(5, TimeUnit.SECONDS);
                queue.complete(claim, () -> {});
            } catch (Exception e) {
                queue.fail(
                        claim,
                        e instanceof PermanentMessageException ? 1 : maxAttempts,
                        retrySeconds,
                        e instanceof PermanentMessageException ? e.getMessage() : "Kafka publication unavailable");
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
        queries.insertBusinessEmailInbox(
                id,
                event.path("eventType").asText(),
                event.path("reference").asText(),
                event.path("recipientEmail").asText(),
                payload);
    }

    @Scheduled(fixedDelayString = "${ccadro.business-email.poll-ms:5000}")
    public void deliver() {
        queries.updateBusinessEmailInbox(processingTimeout);
        if (!enabled || !email.isLiveProviderConfigured() || !portalConfigured()) return;
        // Commit the claim before calling the provider. A crashed delivery remains reviewable.
        var rows = new TransactionTemplate(transactions).execute(status -> {
            var pending = queries.lockBusinessEmailInbox();
            for (var row : pending) queries.updateBusinessEmailInboxForDeliver(row.get("id"));
            return pending;
        });
        if (rows == null) return;
        for (var row : rows) {
            try (var trace =
                    traces == null ? null : traces.resume(parent(row.get("payload_json")), "email.business.deliver")) {
                EmailDispatchResponse response;
                try {
                    var request = BusinessEmailTemplates.render(
                            json.readTree(row.get("payload_json").toString()), properties, portal);
                    response = email.sendEmail(request);
                } catch (Exception e) {
                    int attempts = ((Number) row.get("attempts")).intValue() + 1;
                    queries.scheduleDeliveryRetry(
                            attempts >= maxAttempts ? "FAILED" : "PENDING", retrySeconds, row.get("id"));
                    continue;
                }
                // A failure persisting the acknowledgement must retain PROCESSING for review.
                if ("LIVE".equals(response.getMode()) && "SENT".equals(response.getStatus())) {
                    queries.recordProviderAcceptance(response.getMessageId(), row.get("id"));
                } else queries.recordUncertainDelivery(row.get("id"));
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
                queries.findRecentJobs(),
                "outbox",
                queries.findBusinessEmailOutbox());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Map<String, Object>> page(String scope, PageInput input, String status, String kind) {
        admin(scope);
        return queries.page(input, status, kind);
    }

    public Map<String, Object> configuration(String scope) {
        admin(scope);
        return Map.of(
                "provider",
                email.getProviderStatus(),
                "portalConfigured",
                portalConfigured(),
                "outboxCount",
                queries.countBusinessEmailOutbox());
    }

    @Transactional
    public void retry(UUID id, String actor, String scope, Retry request) {
        admin(scope);
        if (request != null && request.kind() != null && !"BUSINESS".equals(request.kind())) {
            retryDocument(id, actor, request);
            return;
        }
        var rows = queries.lockBusinessEmailInboxForRetry(id);
        if (rows.isEmpty()) {
            if (request == null
                    || request.evidenceReference() == null
                    || request.evidenceReference().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cần ghi lý do phát lại");
            String reason = request.evidenceReference().trim();
            if (queue.retryFailed(
                    JdbcRelayQueue.Queue.BUSINESS,
                    id.toString(),
                    () -> queries.insertRelayRetryAudit(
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
        queries.insertBusinessEmailRetryAudit(UUID.randomUUID(), id, actor, request.evidenceReference());
        queries.updateBusinessEmailInboxForRetry(id);
    }

    private void retryDocument(UUID id, String actor, Retry request) {
        if (!Set.of("CONTRACT", "PAYMENT").contains(request.kind()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại email không hợp lệ");
        boolean payment = "PAYMENT".equals(request.kind());
        EmailInbox inbox = payment ? EmailInbox.PAYMENT : EmailInbox.CONTRACT;
        var rows = queries.lockDocumentDelivery(id, inbox);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!Set.of("FAILED", "REVIEW_REQUIRED").contains(rows.get(0).get("status"))
                || !request.providerChecked()
                || request.evidenceReference() == null
                || request.evidenceReference().isBlank())
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Cần đối soát nhà cung cấp trước khi gửi lại email tài liệu");
        queries.insertDocumentEmailRetryAudit(
                UUID.randomUUID(), request.kind(), id, actor, request.evidenceReference());
        queries.resetDocumentDelivery(id, inbox);
    }

    boolean portalConfigured() {
        try {
            var uri = URI.create(portal);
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
