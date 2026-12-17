package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentInvoiceRepositoryCustom {
    int insertPaymentInvoiceSlots(String customer, String shipment);

    List<Map<String, Object>> lockPaymentInvoiceSlots(String customer, String shipment);

    List<Map<String, Object>> findPaymentTransactions(String customer, String shipment);

    List<Map<String, Object>> lockB2bContracts(String customer, String shipment);
}
