package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface FinancialObservabilityQueryRepositoryCustom {
    PageResult<Map<String, Object>> attempts(PageInput input, String outcome, int hours);

    Map<String, Object> countFinancialTransition(int hours);

    Double countFinancialOperationAttempt(int hours);

    Long countFinancialTransitionForOverview(int hours);

    List<Map<String, Object>> countFinancialOperationAttemptForOverview(int hours);

    Map<String, Object> countOutboxEvent();

    Map<String, Object> countPaymentEmailInbox();

    List<Map<String, Object>> findFinancialOperationAttempt(String traceId);
}
