package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentOutboxRepositoryCustom {
    int insertOutboxEvent(
            UUID outboxId,
            String aggregateType,
            UUID evidenceId,
            String eventType,
            String kafkaTopic,
            String serialized);

    List<Map<String, Object>> findCompanies(String customerId);

    List<Map<String, Object>> findUsers(String createdByUsername);
}
