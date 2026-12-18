package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.entity.PaymentTransaction;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PaymentQueryRepositoryCustom {
    PageResult<PaymentTransaction> payments(PageInput input, String customerId, String status, String shipmentCode);

    Map<String, Object> contractSummary(String owner);

    List<PaymentTransaction> findLatestPaymentsByShipments(List<String> codes, String customer);

    List<B2bContract> findLatestContractsByShipments(List<String> codes, String customer);

    PageResult<B2bContract> findContracts(
            PageInput input, String customerId, String status, String contractType, String shipmentCode);
}
