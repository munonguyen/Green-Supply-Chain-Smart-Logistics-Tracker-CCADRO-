package com.ccadro.notification.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContractMailWorkerRepositoryCustom {
    int insertContractMailInbox(UUID id, String payload);

    int updateContractMailInbox(String parent, UUID id);

    int updateContractMailInboxForDeliver(int attempts, Object status, int retrySeconds, Object id);

    int recordDeliveryOutcome(Object status, String messageId, boolean accepted, Object id);
}
