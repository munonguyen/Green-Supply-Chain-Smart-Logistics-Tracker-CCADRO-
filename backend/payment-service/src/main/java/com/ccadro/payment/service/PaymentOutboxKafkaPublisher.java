package com.ccadro.payment.service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.payment.configuration.EvidenceProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Transactional Outbox Relay: reads PENDING payment evidence events and publishes them idempotently
 * to Kafka (acks=all) before marking PUBLISHED.
 */
@Slf4j
@Component
public class PaymentOutboxKafkaPublisher {

    private final JdbcTemplate jdbc;
    private final EvidenceProperties properties;
    private final com.ccadro.messaging.JdbcRelayQueue queue;
    private final ObjectMapper json;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.ccadro.observability.TraceCarrier traces;

    public PaymentOutboxKafkaPublisher(
            JdbcTemplate jdbc,
            EvidenceProperties properties,
            ObjectMapper json,
            com.ccadro.messaging.JdbcRelayQueue queue,
            @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.json = json;
        this.queue = queue;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${ccadro.evidence.kafka-poll-ms:5000}")
    public void publishPendingEvents() {
        if (!properties.isKafkaEnabled() || kafkaTemplate == null) {
            return;
        }
        for (var claim : queue.claim(com.ccadro.messaging.JdbcRelayQueue.Queue.PAYMENT)) {
            var row = claim.row();
            UUID outboxId = toUuid(row.get("id"));
            UUID evidenceId = toUuid(row.get("aggregate_id"));
            String topic =
                    row.get("kafka_topic") != null ? row.get("kafka_topic").toString() : properties.getKafkaTopic();
            String payloadText = row.get("payload_json").toString();
            try (var trace = traces == null
                    ? null
                    : traces.resume(
                            json.readTree(payloadText).path("traceparent").asText(null), "outbox.payment.publish")) {
                com.ccadro.messaging.KafkaPayloadLimit.verify(payloadText);
                String partitionKey = resolvePartitionKey(payloadText, evidenceId);
                kafkaTemplate.send(topic, partitionKey, payloadText).get(5, TimeUnit.SECONDS);

                queue.complete(claim, () -> {
                    if (evidenceId != null) {
                        jdbc.update(
                                """
UPDATE payment_evidence
SET delivery_status = CASE WHEN delivery_status IN ('DELIVERED','QUEUED','PROVIDER_ACCEPTED','REVIEW_REQUIRED') THEN delivery_status ELSE 'KAFKA_PUBLISHED' END,
    kafka_topic = ?,
    kafka_published_at = COALESCE(kafka_published_at, NOW()),
    last_error = NULL
WHERE id = ?
""",
                                topic,
                                evidenceId);
                    }
                });
            } catch (Exception ex) {
                int limit = ex instanceof com.ccadro.observability.PermanentMessageException
                        ? 1
                        : properties.getMaxAttempts();
                String reason = ex instanceof com.ccadro.observability.PermanentMessageException
                        ? ex.getMessage()
                        : "Kafka publication unavailable";
                queue.fail(claim, limit, properties.getRetrySeconds(), reason, () -> {
                    jdbc.update(
                            "UPDATE payment_evidence SET attempts=?,delivery_status=CASE WHEN delivery_status"
                                    + " IN ('DELIVERED','PROVIDER_ACCEPTED','QUEUED','REVIEW_REQUIRED') THEN"
                                    + " delivery_status ELSE ? END,last_error=? WHERE id=?",
                            claim.attempt(),
                            claim.attempt() >= limit ? "FAILED" : "PENDING",
                            reason,
                            evidenceId);
                });
                log.warn(
                        "event=outbox.payment.failed event_id={} attempt={} error_type={}",
                        outboxId,
                        claim.attempt(),
                        ex.getClass().getSimpleName());
            }
        }
    }

    private String resolvePartitionKey(String payloadText, UUID evidenceId) {
        try {
            JsonNode node = json.readTree(payloadText);
            // Evidence is immutable and independent across customers' other transactions.
            if (evidenceId != null) return evidenceId.toString();
            if (node.hasNonNull("transactionCode"))
                return node.get("transactionCode").asText();
        } catch (Exception ignored) {
        }
        return evidenceId != null ? evidenceId.toString() : UUID.randomUUID().toString();
    }

    private static UUID toUuid(Object value) {
        if (value instanceof UUID u) {
            return u;
        }
        return value != null ? UUID.fromString(value.toString()) : null;
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "Unknown error";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
