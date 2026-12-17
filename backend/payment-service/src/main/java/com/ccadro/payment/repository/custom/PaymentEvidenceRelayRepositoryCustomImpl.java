package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentEvidenceRelayRepositoryCustomImpl implements PaymentEvidenceRelayRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> lockPaymentEvidence(boolean kafkaEnabled) {
        return jdbc.queryForList(
                "SELECT * FROM payment_evidence WHERE delivery_status='PENDING' AND next_attempt_at <= NOW() "
                        + (kafkaEnabled
                                ? "AND NOT EXISTS (SELECT 1 FROM outbox_event o WHERE o.aggregate_type = 'PAYMENT_EVIDENCE' AND o.aggregate_id = payment_evidence.id)"
                                : "")
                        + " ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED");
    }

    @Override
    public int updatePaymentEvidence(Object id) {
        return jdbc.update("UPDATE payment_evidence SET delivery_status='QUEUED',last_error=NULL WHERE id=?", id);
    }

    @Override
    public int updatePaymentEvidenceForRelay(
            int attempts, Object deliveryStatus, int retrySeconds, String lastError, Object id) {
        return jdbc.update(
                "UPDATE payment_evidence SET attempts = ?, delivery_status = ?, next_attempt_at = CURRENT_TIMESTAMP() + INTERVAL ? SECOND, last_error = ? WHERE id = ?",
                attempts,
                deliveryStatus,
                retrySeconds,
                lastError,
                id);
    }
}
