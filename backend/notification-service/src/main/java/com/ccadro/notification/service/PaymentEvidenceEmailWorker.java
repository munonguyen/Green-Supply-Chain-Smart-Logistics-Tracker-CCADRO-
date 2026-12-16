package com.ccadro.notification.service;

import java.nio.charset.StandardCharsets;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.notification.dto.request.SendEmailRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class PaymentEvidenceEmailWorker {
    private final JdbcTemplate jdbc;
    private final TransactionalEmailService email;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final EmailDeliveryClaims claims;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    @Value("${ccadro.payment-email.max-attempts:10}")
    private int maxAttempts = 10;

    @Value("${ccadro.payment-email.retry-seconds:60}")
    private int retrySeconds = 60;

    @Value("${ccadro.kafka.payment-email-status-topic:ccadro.payment.email.status.v1}")
    private String emailStatusTopic = "ccadro.payment.email.status.v1";

    public PaymentEvidenceEmailWorker(
            JdbcTemplate jdbc,
            TransactionalEmailService email,
            @Nullable KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            EmailDeliveryClaims claims) {
        this.jdbc = jdbc;
        this.email = email;
        this.kafkaTemplate = kafkaTemplate;
        this.claims = claims;
        this.objectMapper = Objects.requireNonNull(objectMapper, "A configured JSON mapper is required");
    }

    @Scheduled(fixedDelayString = "${ccadro.payment-email.poll-ms:15000}")
    public void deliver() {
        claims.recover(EmailDeliveryClaims.Inbox.PAYMENT);
        if (!email.isLiveProviderConfigured()) return;
        for (var row : claims.claim(EmailDeliveryClaims.Inbox.PAYMENT, null)) deliverRow(row);
    }

    public void deliverSingle(UUID eventId) {
        if (!email.isLiveProviderConfigured()) return;
        for (var row : claims.claim(EmailDeliveryClaims.Inbox.PAYMENT, eventId)) deliverRow(row);
    }

    private void deliverRow(Map<String, Object> row) {
        try (var trace =
                traces == null ? null : traces.resume((String) row.get("traceparent"), "email.payment.deliver")) {
            deliverTracedRow(row);
        }
    }

    private void deliverTracedRow(Map<String, Object> row) {
        int attempts = ((Number) row.get("attempts")).intValue() + 1;
        Object eventId = row.get("event_id");
        com.ccadro.notification.dto.response.EmailDispatchResponse result;
        try {
            var req = new SendEmailRequest();
            req.setToEmail((String) row.get("recipient_email"));
            req.setSubject((String) row.get("subject"));
            req.setHtmlContent((String) row.get("html_content"));
            req.setReferenceCode(eventId.toString());
            req.setCategory("PAYMENT_EVIDENCE");
            req.setAttachments(buildAttachments(row));
            req.setIdempotencyKey(eventId.toString());

            result = email.sendEmail(req);
        } catch (Exception e) {
            String nextStatus = attempts >= maxAttempts ? "FAILED" : "PENDING";
            jdbc.update(
                    """
UPDATE payment_email_inbox
SET status = ?, attempts = ?, next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND, last_error = ?,
                                                                                 status_callback_pending = ?
WHERE event_id = ?
  AND status = 'PROCESSING'
""",
                    nextStatus,
                    attempts,
                    retrySeconds,
                    "Email provider failure; retry required",
                    "FAILED".equals(nextStatus),
                    eventId);
            audit(eventId, "FAILED_ATTEMPT", null);
            return;
        }
        // Do not convert a persistence failure after acceptance into another delivery attempt.
        boolean accepted = "LIVE".equals(result.getMode()) && "SENT".equals(result.getStatus());
        claims.complete(() -> {
            jdbc.update(
                    "UPDATE payment_email_inbox SET status='"
                            + (accepted ? "PROVIDER_ACCEPTED" : "REVIEW_REQUIRED")
                            + "',provider_message_id=?,accepted_at=CASE WHEN ? THEN now() ELSE NULL"
                            + " END,last_error=?,status_callback_pending=true WHERE event_id=? AND"
                            + " status='PROCESSING'",
                    result.getMessageId(),
                    accepted,
                    accepted ? null : "Ambiguous provider acknowledgement; check provider before retry",
                    eventId);
            audit(eventId, accepted ? "PROVIDER_ACCEPTED" : "REVIEW_REQUIRED", result.getMessageId());
        });
    }

    private List<Map<String, String>> buildAttachments(Map<String, Object> row) throws java.io.IOException {
        List<Map<String, String>> attachments = new ArrayList<>();
        String contractPdf = asString(row.get("contract_pdf_base64"));
        String receiptPdf = asString(row.get("receipt_pdf_base64"));
        String contractNo = sanitizeFilename(asString(row.get("contract_number")));
        String txCode = sanitizeFilename(asString(row.get("transaction_code")));

        if (contractPdf != null && !contractPdf.isBlank()) {
            String name = contractNo != null ? "HopDong_VanTai_" + contractNo + ".pdf" : "HopDong_VanTai_CCADRO.pdf";
            attachments.add(Map.of("name", name, "content", contractPdf));
        }
        if (receiptPdf != null && !receiptPdf.isBlank()) {
            String name = txCode != null ? "XacNhanThanhToan_" + txCode + ".pdf" : "XacNhanThanhToan_CCADRO.pdf";
            attachments.add(Map.of("name", name, "content", receiptPdf));
        }
        attachments.add(archive(row));
        return attachments;
    }

    // Brevo supports ZIP, but not .json as a standalone attachment.
    private Map<String, String> archive(Map<String, Object> row) throws java.io.IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            var entries = new LinkedHashMap<String, String>();
            entries.put("evidence.json", (String) row.get("snapshot_json"));
            entries.put("confirmation.html", (String) row.get("html_content"));
            entries.put(
                    "checksums.txt",
                    row.get("snapshot_sha256")
                            + "  evidence.json\n"
                            + row.get("html_sha256")
                            + "  confirmation.html\n");
            for (var entry : entries.entrySet()) {
                var file = new java.util.zip.ZipEntry(entry.getKey());
                file.setTime(0);
                zip.putNextEntry(file);
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return Map.of(
                "name",
                "CCADRO-" + row.get("event_id") + ".zip",
                "content",
                Base64.getEncoder().encodeToString(bytes.toByteArray()));
    }

    @Scheduled(fixedDelayString = "${ccadro.payment-email.callback-poll-ms:5000}")
    public void publishStatusCallbacks() {
        if (kafkaTemplate == null) return;
        for (var claim : claims.claimCallbacks()) {
            var row = claim.row();
            try (var trace = traces == null
                    ? null
                    : traces.resume((String) row.get("traceparent"), "outbox.email_status.publish")) {
                boolean accepted = "PROVIDER_ACCEPTED".equals(row.get("status"));
                var event = new LinkedHashMap<String, Object>();
                event.put("statusVersion", row.getOrDefault("status_version", 0));
                event.put("evidenceId", row.get("event_id").toString());
                event.put("transactionCode", row.get("transaction_code"));
                event.put("contractNumber", row.get("contract_number"));
                event.put("status", accepted ? "SENT" : row.get("status"));
                event.put("providerMessageId", row.get("provider_message_id"));
                event.put(
                        "sentAt",
                        accepted && row.get("accepted_at") instanceof java.util.Date at
                                ? at.toInstant().toString()
                                : null);
                event.put("errorMessage", row.get("last_error"));
                kafkaTemplate
                        .send(emailStatusTopic, row.get("event_id").toString(), objectMapper.writeValueAsString(event))
                        .get(5, java.util.concurrent.TimeUnit.SECONDS);
                claims.completeCallback(claim);
            } catch (Exception ex) {
                claims.failCallback(claim);
                log.warn("Payment email status callback remains pending for retry");
            }
        }
    }

    private void audit(Object id, String outcome, String messageId) {
        jdbc.update(
                "INSERT INTO payment_email_attempt(id,event_id,outcome,provider_message_id)" + " VALUES(?,?,?,?)",
                UUID.randomUUID(),
                id,
                outcome,
                messageId);
    }

    private static String asString(Object v) {
        return v == null ? null : v.toString();
    }

    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
