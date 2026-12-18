package com.ccadro.notification.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentEvidenceEmailWorkerRepositoryCustom {
    int updatePaymentEmailInbox(
            String nextStatus,
            int attempts,
            int retrySeconds,
            String lastError,
            boolean statusCallbackPending,
            Object eventId);

    int updatePaymentEmailInboxForDeliverTracedRow(
            String messageId, boolean accepted, Object lastError, Object eventId);

    int insertPaymentEmailAttempt(UUID randomUUID, Object id, String outcome, String messageId);
}
