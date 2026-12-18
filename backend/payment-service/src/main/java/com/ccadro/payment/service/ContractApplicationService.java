package com.ccadro.payment.service;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.payment.dto.request.CreateContractRequest;
import com.ccadro.payment.dto.response.B2bContractResponse;
import com.ccadro.payment.dto.response.ContractSlaEventResponse;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContractApplicationService {
    private final ContractService contractService;
    private final FinancialActorAccess access;

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<B2bContractResponse> getContracts(
            String customerId,
            String contractType,
            String status,
            String shipmentCode,
            String q,
            boolean includeDeleted,
            ServiceActor caller) {
        customerId = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return contractService.getContracts(customerId, contractType, status, shipmentCode, q, includeDeleted);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public B2bContractResponse getContract(String contractNumber, ServiceActor caller) {
        access.requireCustomer(
                contractService.getContract(contractNumber).getCustomerId(), caller.username(), caller.scope());
        return contractService.getContract(contractNumber);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<ContractSlaEventResponse> getContractEvents(String contractNumber, ServiceActor caller) {
        access.requireCustomer(
                contractService.getContract(contractNumber).getCustomerId(), caller.username(), caller.scope());
        return contractService.getContractEvents(contractNumber);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public B2bContractResponse createContract(CreateContractRequest request, ServiceActor caller) {
        access.requireCustomer(request.getCustomerId(), caller.username(), caller.scope());
        return contractService.createContract(request);
    }
}
