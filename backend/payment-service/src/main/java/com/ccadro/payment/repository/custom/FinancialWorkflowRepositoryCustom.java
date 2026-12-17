package com.ccadro.payment.repository.custom;

import java.util.UUID;

import io.micrometer.core.instrument.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface FinancialWorkflowRepositoryCustom {
    void insertFinancialOperationAttempt(
            UUID id, String service, String operation, String reference, String traceId, String spanId);

    void updateFinancialOperationAttempt(String reference, String from, String to, UUID id);

    int insertFinancialTransition(
            UUID randomUUID,
            UUID attemptId,
            String reference,
            String operation,
            String from,
            String to,
            String traceId);

    void updateFinancialOperationAttemptForReference(String reference, UUID id);

    void updateFinancialOperationAttemptForFinish(String outcome, double elapsed, Object simpleName, UUID id);
}
