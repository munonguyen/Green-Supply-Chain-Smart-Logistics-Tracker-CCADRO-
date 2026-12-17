package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentJourneyRepositoryCustom {
    List<Map<String, Object>> findPaymentTransactions(String code);

    List<Map<String, Object>> findB2bContracts(Object shipmentCode, Object customerId);

    List<Map<String, Object>> findPaymentEvidence(String code);

    List<Map<String, Object>> findPayosOrders(String code);
}
