package com.ccadro.payment.controller;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.payment.dto.ApiResponse;
import com.ccadro.payment.dto.request.ConfirmPaymentRequest;
import com.ccadro.payment.dto.request.CreatePaymentRequest;
import com.ccadro.payment.dto.request.PaymentWebhookCallbackRequest;
import com.ccadro.payment.dto.request.RefundPaymentRequest;
import com.ccadro.payment.dto.response.PaymentAuditLogResponse;
import com.ccadro.payment.dto.response.PaymentSummaryResponse;
import com.ccadro.payment.dto.response.PaymentTransactionResponse;
import com.ccadro.payment.service.PaymentApplicationService;
import com.ccadro.payment.service.PaymentService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.RequiredArgsConstructor;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(
        name = "Payment & Green Billing",
        description = "Quản lý thanh toán B2B, VietQR, VNPay, thẻ doanh nghiệp & công nợ Xanh Net-30")
@PreAuthorize(ServicePermissions.ADMIN)
public class PaymentController {
    private final PaymentApplicationService application;

    private final PaymentService paymentService;

    private final com.ccadro.payment.service.PayosService payosService;
    private final com.ccadro.payment.service.PaymentEvidenceService evidenceService;

    @GetMapping("/{transactionCode}/evidence")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> evidence(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(evidenceService.get(transactionCode, caller.username(), caller.scope()));
    }

    @PostMapping("/{transactionCode}/evidence/retry")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<String> retryEvidence(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        evidenceService.retry(transactionCode, caller.username(), caller.scope());
        return ApiResponse.success("Đã xếp hàng thử gửi lại");
    }

    @GetMapping
    @Operation(summary = "Danh sách giao dịch thanh toán & hóa đơn B2B (Elastic search ?q=, Xóa mềm & lọc)")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<List<PaymentTransactionResponse>> getPayments(
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String shipmentCode,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                application.getPayments(customerId, status, shipmentCode, q, includeDeleted, caller));
    }

    @DeleteMapping("/{transactionCode}")
    @Operation(summary = "Xóa mềm giao dịch/hóa đơn B2B")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<PaymentTransactionResponse> softDeletePayment(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã xóa mềm giao dịch thanh toán",
                paymentService.softDeletePayment(transactionCode, caller.username()));
    }

    @PostMapping("/{transactionCode}/restore")
    @Operation(summary = "Khôi phục giao dịch thanh toán đã xóa mềm")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<PaymentTransactionResponse> restorePayment(@PathVariable String transactionCode) {
        return ApiResponse.success("Đã khôi phục giao dịch thanh toán", paymentService.restorePayment(transactionCode));
    }

    @GetMapping("/summary")
    @Operation(summary = "Thống kê tổng quan thanh toán, công nợ Net-30 và ưu đãi cước xanh ESG")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<PaymentSummaryResponse> getSummary(
            @RequestParam(required = false) String customerId, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getSummary(customerId, caller));
    }

    @GetMapping("/{transactionCode}")
    @Operation(summary = "Xem chi tiết giao dịch & hóa đơn VAT theo mã giao dịch")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<PaymentTransactionResponse> getPaymentDetail(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getPaymentDetail(transactionCode, caller));
    }

    @GetMapping("/{transactionCode}/logs")
    @Operation(summary = "Xem lịch sử đối soát trạng thái giao dịch")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<List<PaymentAuditLogResponse>> getPaymentLogs(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getPaymentLogs(transactionCode, caller));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Khởi tạo yêu cầu thanh toán & sinh hóa đơn điện tử VAT")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<PaymentTransactionResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã khởi tạo hóa đơn & yêu cầu thanh toán thành công", application.createPayment(request, caller));
    }

    @PostMapping("/{transactionCode}/confirm")
    @Operation(summary = "Xác nhận thanh toán thành công (VietQR / VNPay / MoMo / Thẻ)")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<PaymentTransactionResponse> confirmPayment(
            @PathVariable String transactionCode,
            @RequestBody ConfirmPaymentRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        request.setActor(caller.username());
        return ApiResponse.success(
                "Đã ghi nhận đối soát thanh toán", paymentService.confirmPayment(transactionCode, request));
    }

    @PostMapping("/{transactionCode}/refund")
    @Operation(summary = "Ghi nhận hoàn tiền ngoài hệ thống đã đối soát; không chuyển tiền")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<PaymentTransactionResponse> refundPayment(
            @PathVariable String transactionCode,
            @RequestBody RefundPaymentRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        request.setActor(caller.username());
        return ApiResponse.success(
                "Đã ghi nhận chứng từ hoàn tiền ngoài hệ thống",
                paymentService.refundPayment(transactionCode, request));
    }

    @PostMapping("/{transactionCode}/cancel")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<PaymentTransactionResponse> cancelPayment(
            @PathVariable String transactionCode,
            @RequestBody RefundPaymentRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        request.setActor(caller.username());
        return ApiResponse.success(paymentService.cancelPayment(transactionCode, request));
    }

    @GetMapping("/gateway/status")
    @Operation(summary = "Kiểm tra trạng thái kết nối cổng thanh toán bên thứ 3 (VNPay/PayOS vs SANDBOX)")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> getGatewayStatus() {
        return ApiResponse.success(paymentService.getGatewayStatus());
    }

    @PostMapping("/{transactionCode}/checkout-session")
    @Operation(
            summary = "Khởi tạo phiên chuyển hướng cổng thanh toán bên thứ 3 (VNPay HMAC-SHA512 / PayOS / Sandbox QR)")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> createCheckoutSession(
            @PathVariable String transactionCode,
            @RequestParam(defaultValue = "PAYOS") String provider,
            @AuthenticationPrincipal ServiceActor caller) {
        if (!"PAYOS".equalsIgnoreCase(provider))
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Sử dụng PAYOS cho luồng thanh toán này");
        return ApiResponse.success(
                "Đã khởi tạo phiên thanh toán",
                payosService.checkout(transactionCode, caller.username(), caller.scope()));
    }

    @PostMapping("/{transactionCode}/reconcile")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> reconcile(
            @PathVariable String transactionCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(payosService.reconcile(transactionCode, caller.username(), caller.scope()));
    }

    @PostMapping("/webhook/payos")
    @PreAuthorize(ServicePermissions.PUBLIC)
    public ApiResponse<String> payosWebhook(@RequestBody com.fasterxml.jackson.databind.JsonNode payload) {
        payosService.webhook(payload);
        return ApiResponse.success("Đã tiếp nhận PayOS");
    }

    @PostMapping("/webhook/{provider}")
    @Operation(summary = "Nhận Webhook đối soát tự động từ cổng thanh toán (VietQR / VNPay / MoMo) kèm chữ ký HMAC")
    @PreAuthorize(ServicePermissions.PUBLIC)
    public ApiResponse<PaymentTransactionResponse> handleWebhook(
            @PathVariable String provider, @Valid @RequestBody PaymentWebhookCallbackRequest request) {
        return ApiResponse.success(
                "Webhook đối soát thành công", paymentService.processWebhookCallback(provider, request));
    }
}
