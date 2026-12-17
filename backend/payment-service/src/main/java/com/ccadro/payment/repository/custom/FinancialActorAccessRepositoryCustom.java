package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface FinancialActorAccessRepositoryCustom {
    Integer countUsers(String username, String customerId);

    List<Map<String, Object>> findUsers(String actor);
}
