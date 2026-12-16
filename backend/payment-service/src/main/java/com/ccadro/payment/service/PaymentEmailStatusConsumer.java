package com.ccadro.payment.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Consumes email delivery status callbacks published by notification-service
 * on ccadro.payment.email.status.v1 so Admin & B2B Customer UI reflect real-time state.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEmailStatusConsumer {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @KafkaListener(
            topics = "${ccadro.evidence.email-status-topic:ccadro.payment.email.status.v1}",
            groupId = "${spring.application.name:payment-service}-email-status",
            containerFactory = "financialKafkaListenerContainerFactory")
    @Transactional
    public void onEmailStatus(String payload) {
        try {
            JsonNode node = json.readTree(payload);
            String evidenceIdRaw = node.path("evidenceId").asText("");
            if (evidenceIdRaw.isBlank()) {
                throw new IllegalArgumentException("Missing evidence identifier");
            }
            UUID evidenceId = UUID.fromString(evidenceIdRaw);
            String providerStatus = node.path("status").asText("UNKNOWN");
            if (!java.util.Set.of("DELIVERED", "SENT", "REVIEW_REQUIRED", "FAILED", "QUEUED")
                    .contains(providerStatus)) throw new IllegalArgumentException("Unsupported delivery status");
            if (node.has("statusVersion")
                    && (!node.path("statusVersion").canConvertToLong()
                            || node.path("statusVersion").asLong() < 0))
                throw new IllegalArgumentException("Invalid status version");
            long version = node.path("statusVersion").asLong(0);

            String messageId = node.path("providerMessageId").asText(null);
            String sentAtRaw = node.path("sentAt").asText(null);
            String errorMessage = node.path("errorMessage").asText(null);

            String evidenceState;
            if ("DELIVERED".equalsIgnoreCase(providerStatus)) {
                evidenceState = "DELIVERED";
            } else if ("SENT".equalsIgnoreCase(providerStatus)) {
                evidenceState = "PROVIDER_ACCEPTED";
            } else if ("REVIEW_REQUIRED".equalsIgnoreCase(providerStatus)) {
                evidenceState = "REVIEW_REQUIRED";
            } else if ("FAILED".equalsIgnoreCase(providerStatus)) {
                evidenceState = "FAILED";
            } else {
                evidenceState = "QUEUED";
            }

            Timestamp deliveredAt = null;
            if ("DELIVERED".equals(evidenceState) && sentAtRaw != null && !sentAtRaw.isBlank()) {
                try {
                    deliveredAt = Timestamp.from(Instant.parse(sentAtRaw));
                } catch (Exception ignored) {
                }
            }
            if (deliveredAt == null && "DELIVERED".equals(evidenceState)) {
                deliveredAt = Timestamp.from(Instant.now());
            }

            int changed = jdbc.update(
                    """
                    UPDATE payment_evidence
                    SET delivery_status = ?,
                        email_provider_status = ?,
                        email_provider_message_id = ?,
                        email_delivered_at = COALESCE(?, email_delivered_at),
                        last_error = ?,email_status_version = ?
                    WHERE id = ?
                      AND ((?=0 AND email_status_version=0) OR email_status_version<?)
                      AND NOT (delivery_status='DELIVERED' AND ?<>'DELIVERED')
                      AND NOT (delivery_status='PROVIDER_ACCEPTED' AND ?='QUEUED')
                    """,
                    evidenceState,
                    providerStatus,
                    messageId,
                    deliveredAt,
                    "FAILED".equals(evidenceState) ? errorMessage : null,
                    version,
                    evidenceId,
                    version,
                    version,
                    evidenceState,
                    evidenceState);
            if (changed == 0
                    && jdbc.queryForObject(
                                    "SELECT count(*) FROM payment_evidence WHERE id=?", Integer.class, evidenceId)
                            == 0) throw new IllegalStateException("Evidence not yet available for email status");
            log.info(
                    "event=payment.email_status.processed applied={} status={} version={}",
                    changed > 0,
                    evidenceState,
                    version);
        } catch (Exception ex) {
            log.warn(
                    "event=payment.email_status.failed error_type={}",
                    ex.getClass().getSimpleName());
            if (ex instanceof IllegalArgumentException
                    || ex instanceof com.fasterxml.jackson.core.JsonProcessingException)
                throw new com.ccadro.observability.PermanentMessageException("Invalid email status event", ex);
            throw new IllegalStateException("Email status persistence failed; offset must remain uncommitted", ex);
        }
    }
}
