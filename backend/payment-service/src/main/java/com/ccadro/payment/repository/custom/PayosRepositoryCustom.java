package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PayosRepositoryCustom {
    int insertPayosOrders(String code, Long totalAmountVnd, String shipmentCode, String customerId);

    List<Map<String, Object>> findPayosOrders(String customerId, String shipmentCode);

    int updatePayosOrders(String link, String state, long orderCode);

    List<Map<String, Object>> findPayosOrdersForWebhook(long orderCode);

    List<Map<String, Object>> findPayosOrdersForReconcile(String code);

    int updatePayosOrdersForApplyRemote(String state, long paid, String reference, long orderCode);

    int applySettledPayment(long orderCode);

    String findCompanies(String customerId);

    int insertPaymentAuditLogs(UUID randomUUID, String transactionCode, String previous, String reference);

    int cancelPendingPayment(long orderCode);

    int updatePayosOrdersForUnknown(long orderCode);

    int updatePayosOrdersForReview(String note, long orderCode);

    Integer countB2bContracts(String shipmentCode, String customerId, Long baseFreightVnd);
}
