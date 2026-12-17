package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.notification.repository.projection.EmailInbox;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface BusinessEmailRepositoryCustom {
    PageResult<Map<String, Object>> page(PageInput input, String status, String kind);

    int insertBusinessEmailInbox(
            UUID id, String eventType, String aggregateReference, String recipientEmail, String payload);

    int updateBusinessEmailInbox(int processingTimeout);

    List<Map<String, Object>> lockBusinessEmailInbox();

    int updateBusinessEmailInboxForDeliver(Object id);

    int scheduleDeliveryRetry(Object status, int retrySeconds, Object id);

    int recordProviderAcceptance(String messageId, Object id);

    int recordUncertainDelivery(Object id);

    List<Map<String, Object>> findRecentJobs();

    List<Map<String, Object>> findBusinessEmailOutbox();

    Long countBusinessEmailOutbox();

    List<Map<String, Object>> lockBusinessEmailInboxForRetry(UUID id);

    int insertRelayRetryAudit(String id, String eventId, String queueName, String actor, String reason);

    int insertBusinessEmailRetryAudit(UUID randomUUID, UUID id, String actor, String evidenceReference);

    int updateBusinessEmailInboxForRetry(UUID id);

    List<Map<String, Object>> lockDocumentDelivery(UUID id, EmailInbox inbox);

    int insertDocumentEmailRetryAudit(UUID randomUUID, String kind, UUID id, String actor, String evidenceReference);

    int resetDocumentDelivery(UUID id, EmailInbox inbox);
}
