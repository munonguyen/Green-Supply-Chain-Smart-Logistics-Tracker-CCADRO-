package com.ccadro.payment.service;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.payment.dto.request.ConfirmPaymentRequest;
import com.ccadro.payment.dto.request.CreatePaymentRequest;
import com.ccadro.payment.dto.request.RefundPaymentRequest;
import com.ccadro.payment.dto.response.PaymentAuditLogResponse;
import com.ccadro.payment.dto.response.PaymentSummaryResponse;
import com.ccadro.payment.dto.response.PaymentTransactionResponse;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentApplicationService {
    private final PayosService payosService;
    private final PaymentService paymentService;
    private final PaymentInvoiceService invoiceService;
    private final FinancialActorAccess access;

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<PaymentTransactionResponse> getPayments(
            String customerId,
            String status,
            String shipmentCode,
            String q,
            boolean includeDeleted,
            ServiceActor caller) {
        customerId = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return paymentService.getPayments(customerId, status, shipmentCode, q, includeDeleted);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PaymentSummaryResponse getSummary(String customerId, ServiceActor caller) {
        customerId = access.effectiveCustomer(customerId, caller.username(), caller.scope());
        return paymentService.getSummary(customerId);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PaymentTransactionResponse getPaymentDetail(String transactionCode, ServiceActor caller) {
        access.requireCustomer(
                paymentService.getByTransactionCode(transactionCode).getCustomerId(),
                caller.username(),
                caller.scope());
        return paymentService.getByTransactionCode(transactionCode);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public List<PaymentAuditLogResponse> getPaymentLogs(String transactionCode, ServiceActor caller) {
        access.requireCustomer(
                paymentService.getByTransactionCode(transactionCode).getCustomerId(),
                caller.username(),
                caller.scope());
        return paymentService.getAuditLogs(transactionCode);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PaymentTransactionResponse createPayment(CreatePaymentRequest request, ServiceActor caller) {
        if (caller.email().isBlank())
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Tài khoản cần có email nhận hồ sơ");
        access.requireCustomer(request.getCustomerId(), caller.username(), caller.scope());
        request.setCreatedByUsername(caller.username());
        request.setReceiptEmail(caller.email());
        if (Boolean.TRUE.equals(request.getInstantConfirm())) requireAdmin(caller.scope());
        return invoiceService.issue(request);
    }

    private void requireAdmin(String scope) {
        if (scope == null || !java.util.Arrays.asList(scope.split("\\s+")).contains("ROLE_ADMIN"))
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Chỉ ADMIN được đối soát thanh toán thủ công");
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public PaymentTransactionResponse confirmPayment(
            String transactionCode, ConfirmPaymentRequest request, ServiceActor caller) {
        request.setActor(caller.username());
        return paymentService.confirmPayment(transactionCode, request);
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public PaymentTransactionResponse refundPayment(
            String transactionCode, RefundPaymentRequest request, ServiceActor caller) {
        request.setActor(caller.username());
        return paymentService.refundPayment(transactionCode, request);
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public PaymentTransactionResponse cancelPayment(
            String transactionCode, RefundPaymentRequest request, ServiceActor caller) {
        request.setActor(caller.username());
        return paymentService.cancelPayment(transactionCode, request);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Map<String, Object> createCheckoutSession(String transactionCode, String provider, ServiceActor caller) {
        if (!"PAYOS".equalsIgnoreCase(provider))
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Sử dụng PAYOS cho luồng thanh toán này");
        return payosService.checkout(transactionCode, caller.username(), caller.scope());
    }
}
