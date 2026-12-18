package com.ccadro.notification.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface FinancialRecoveryAuditRepositoryCustom {
    int insertFinancialDeadLetter(
            UUID randomUUID,
            String sourceService,
            String topic,
            int partition,
            long offset,
            Object traceId,
            String simpleName);
}
