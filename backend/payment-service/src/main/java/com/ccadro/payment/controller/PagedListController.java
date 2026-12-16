package com.ccadro.payment.controller;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.pagination.*;
import com.ccadro.payment.dto.response.*;
import com.ccadro.payment.entity.*;
import com.ccadro.payment.mapper.*;
import com.ccadro.payment.service.PaymentListQueryService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PagedListController {
    PaymentListQueryService application;

    @GetMapping("/payments/page")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<PageResult<PaymentTransactionResponse>> payments(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String shipmentCode,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.payments(input, customerId, status, shipmentCode, caller));
    }

    @GetMapping("/contracts/page")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<PageResult<B2bContractResponse>> contracts(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String contractType,
            @RequestParam(required = false) String shipmentCode,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.contracts(input, customerId, status, contractType, shipmentCode, caller));
    }

    @GetMapping("/payments/for-shipments")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<List<PaymentTransactionResponse>> shipmentPayments(
            @RequestParam List<String> codes,
            @RequestParam(required = false) String customerId,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.shipmentPayments(codes, customerId, caller));
    }

    @GetMapping("/contracts/for-shipments")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<List<B2bContractResponse>> shipmentContracts(
            @RequestParam List<String> codes,
            @RequestParam(required = false) String customerId,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.shipmentContracts(codes, customerId, caller));
    }

    @GetMapping("/contracts/summary")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<Map<String, Object>> contractSummary(
            @RequestParam(required = false) String customerId, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.contractSummary(customerId, caller));
    }

    @GetMapping("/contracts/partnership")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<B2bContractResponse> partnership(
            @RequestParam(required = false) String customerId, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.partnership(customerId, caller));
    }
}
