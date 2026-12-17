package com.ccadro.payment.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentOutboxKafkaPublisherRepositoryCustom {
    int updatePaymentEvidence(String topic, UUID evidenceId);

    int updatePaymentEvidenceForPublishPendingEvents(int attempt, Object attempt2, String reason, UUID evidenceId);
}
