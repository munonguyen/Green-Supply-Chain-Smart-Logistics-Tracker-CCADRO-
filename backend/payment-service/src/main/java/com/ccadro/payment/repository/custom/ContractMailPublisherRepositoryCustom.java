package com.ccadro.payment.repository.custom;

import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContractMailPublisherRepositoryCustom {
    Map<String, Object> findContractReview(Object contractNumber);
}
