package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentReconciliationJobRepositoryCustom {
    List<Map<String, Object>> findPayosOrders();

    int updatePayosOrders(long code);

    int updatePayosOrdersForReconcileDue(long code);
}
