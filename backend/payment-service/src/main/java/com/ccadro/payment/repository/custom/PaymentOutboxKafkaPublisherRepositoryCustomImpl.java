package com.ccadro.payment.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentOutboxKafkaPublisherRepositoryCustomImpl implements PaymentOutboxKafkaPublisherRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int updatePaymentEvidence(String topic, UUID evidenceId) {
        return jdbc.update(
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

    @Override
    public int updatePaymentEvidenceForPublishPendingEvents(
            int attempt, Object attempt2, String reason, UUID evidenceId) {
        return jdbc.update(
                "UPDATE payment_evidence SET attempts=?,delivery_status=CASE WHEN delivery_status"
                        + " IN ('DELIVERED','PROVIDER_ACCEPTED','QUEUED','REVIEW_REQUIRED') THEN"
                        + " delivery_status ELSE ? END,last_error=? WHERE id=?",
                attempt,
                attempt2,
                reason,
                evidenceId);
    }
}
