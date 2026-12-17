package com.ccadro.payment.repository.custom;

import java.sql.Timestamp;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentEmailStatusConsumerRepositoryCustom {
    int updatePaymentEvidence(
            String evidenceState,
            String providerStatus,
            String messageId,
            Timestamp deliveredAt,
            Object lastError,
            long version,
            UUID evidenceId);

    Integer countPaymentEvidence(UUID evidenceId);
}
