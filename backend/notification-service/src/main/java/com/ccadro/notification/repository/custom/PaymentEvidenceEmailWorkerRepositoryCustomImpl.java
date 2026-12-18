package com.ccadro.notification.repository.custom;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentEvidenceEmailWorkerRepositoryCustomImpl implements PaymentEvidenceEmailWorkerRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int updatePaymentEmailInbox(
            String nextStatus,
            int attempts,
            int retrySeconds,
            String lastError,
            boolean statusCallbackPending,
            Object eventId) {
        return jdbc.update(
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
                lastError,
                statusCallbackPending,
                eventId);
    }

    @Override
    public int updatePaymentEmailInboxForDeliverTracedRow(
            String messageId, boolean accepted, Object lastError, Object eventId) {
        return jdbc.update(
                "UPDATE payment_email_inbox SET status='"
                        + (accepted ? "PROVIDER_ACCEPTED" : "REVIEW_REQUIRED")
                        + "',provider_message_id=?,accepted_at=CASE WHEN ? THEN now() ELSE NULL"
                        + " END,last_error=?,status_callback_pending=true WHERE event_id=? AND"
                        + " status='PROCESSING'",
                messageId,
                accepted,
                lastError,
                eventId);
    }

    @Override
    public int insertPaymentEmailAttempt(UUID randomUUID, Object id, String outcome, String messageId) {
        return jdbc.update(
                "INSERT INTO payment_email_attempt(id,event_id,outcome,provider_message_id)" + " VALUES(?,?,?,?)",
                randomUUID,
                id,
                outcome,
                messageId);
    }
}
