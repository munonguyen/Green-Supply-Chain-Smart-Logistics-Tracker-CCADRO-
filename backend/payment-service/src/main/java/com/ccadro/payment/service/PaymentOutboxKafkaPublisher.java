package com.ccadro.payment.service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.messaging.KafkaPayloadLimit;
import com.ccadro.observability.PermanentMessageException;
import com.ccadro.observability.TraceCarrier;
import com.ccadro.payment.configuration.EvidenceProperties;
import com.ccadro.payment.repository.custom.PaymentOutboxKafkaPublisherRepositoryCustom;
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
    private final PaymentOutboxKafkaPublisherRepositoryCustom queries;

    private final EvidenceProperties properties;
    private final JdbcRelayQueue queue;
    private final ObjectMapper json;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Autowired(required = false)
    private TraceCarrier traces;

    public PaymentOutboxKafkaPublisher(
            PaymentOutboxKafkaPublisherRepositoryCustom queries,
            EvidenceProperties properties,
            ObjectMapper json,
            JdbcRelayQueue queue,
            @Autowired(required = false) KafkaTemplate<String, String> kafkaTemplate) {
        this.queries = queries;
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
        for (var claim : queue.claim(JdbcRelayQueue.Queue.PAYMENT)) {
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
                KafkaPayloadLimit.verify(payloadText);
                String partitionKey = resolvePartitionKey(payloadText, evidenceId);
                kafkaTemplate.send(topic, partitionKey, payloadText).get(5, TimeUnit.SECONDS);

                queue.complete(claim, () -> {
                    if (evidenceId != null) {
                        queries.updatePaymentEvidence(topic, evidenceId);
                    }
                });
            } catch (Exception ex) {
                int limit = ex instanceof PermanentMessageException ? 1 : properties.getMaxAttempts();
                String reason =
                        ex instanceof PermanentMessageException ? ex.getMessage() : "Kafka publication unavailable";
                queue.fail(claim, limit, properties.getRetrySeconds(), reason, () -> {
                    queries.updatePaymentEvidenceForPublishPendingEvents(
                            claim.attempt(), claim.attempt() >= limit ? "FAILED" : "PENDING", reason, evidenceId);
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
