package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentEvidenceRelayRepositoryCustom {
    List<Map<String, Object>> lockPaymentEvidence(boolean kafkaEnabled);

    int updatePaymentEvidence(Object id);

    int updatePaymentEvidenceForRelay(
            int attempts, Object deliveryStatus, int retrySeconds, String lastError, Object id);
}
