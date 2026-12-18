package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface RelayRecoveryRepositoryCustom {
    List<Map<String, Object>> findOutboxEvent();

    int insertRelayRetryAudit(String id, String eventId, String kind, String username, String reason);
}
