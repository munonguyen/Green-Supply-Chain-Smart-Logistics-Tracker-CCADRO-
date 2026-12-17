package com.ccadro.payment.repository.custom;

import java.sql.Timestamp;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentEmailStatusConsumerRepositoryCustomImpl implements PaymentEmailStatusConsumerRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int updatePaymentEvidence(
            String evidenceState,
            String providerStatus,
            String messageId,
            Timestamp deliveredAt,
            Object lastError,
            long version,
            UUID evidenceId) {
        return jdbc.update(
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
                lastError,
                version,
                evidenceId,
                version,
                version,
                evidenceState,
                evidenceState);
    }

    @Override
    public Integer countPaymentEvidence(UUID evidenceId) {
        return jdbc.queryForObject("SELECT count(*) FROM payment_evidence WHERE id=?", Integer.class, evidenceId);
    }
}
