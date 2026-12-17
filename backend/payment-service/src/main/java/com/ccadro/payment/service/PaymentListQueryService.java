package com.ccadro.payment.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.pagination.validation.BatchSizeValidator;
import com.ccadro.payment.dto.response.B2bContractResponse;
import com.ccadro.payment.dto.response.PaymentTransactionResponse;
import com.ccadro.payment.mapper.ContractMapper;
import com.ccadro.payment.mapper.PaymentMapper;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.custom.PaymentQueryRepositoryCustom;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class PaymentListQueryService {
    private final PaymentQueryRepositoryCustom queries;

    private final B2bContractRepository contractRepository;
    private final FinancialActorAccess access;
    private final PaymentMapper payments;
    private final ContractMapper contracts;

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageResult<PaymentTransactionResponse> payments(
            PageInput input, String customerId, String status, String shipmentCode, ServiceActor caller) {
        customerId = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        if (customerId != null && customerId.isBlank()) customerId = null;
        return queries.payments(input, customerId, status, shipmentCode).map(payments::toResponse);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageResult<B2bContractResponse> contracts(
            PageInput input,
            String customerId,
            String status,
            String contractType,
            String shipmentCode,
            ServiceActor caller) {
        customerId = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return queries.findContracts(
                        input,
                        filters(
                                "customerId",
                                customerId,
                                "contractStatus",
                                status,
                                "contractType",
                                contractType,
                                "shipmentCode",
                                shipmentCode))
                .map(contracts::toResponse);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<PaymentTransactionResponse> shipmentPayments(
            List<String> codes, String customerId, ServiceActor caller) {
        String owner = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        BatchSizeValidator.requireAtMost(codes, 100, "Tối đa 100 vận đơn mỗi lần tra cứu");
        return queries.findLatestPaymentsByShipments(codes, owner).stream()
                .map(payments::toResponse)
                .toList();
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<B2bContractResponse> shipmentContracts(List<String> codes, String customerId, ServiceActor caller) {
        String owner = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        BatchSizeValidator.requireAtMost(codes, 100, "Tối đa 100 vận đơn mỗi lần tra cứu");
        return queries.findLatestContractsByShipments(codes, owner).stream()
                .map(contracts::toResponse)
                .toList();
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Map<String, Object> contractSummary(String customerId, ServiceActor caller) {
        String owner = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return queries.contractSummary(owner);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public B2bContractResponse partnership(String customerId, ServiceActor caller) {
        String owner = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return owner == null
                ? null
                : contractRepository
                        .findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
                                owner, "MASTER_MSA", "SIGNED_ACTIVE")
                        .map(contracts::toResponse)
                        .orElse(null);
    }
}
