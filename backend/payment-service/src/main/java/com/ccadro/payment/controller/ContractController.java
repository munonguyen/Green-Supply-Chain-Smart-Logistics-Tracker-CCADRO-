package com.ccadro.payment.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.payment.dto.ApiResponse;
import com.ccadro.payment.dto.request.CreateContractRequest;
import com.ccadro.payment.dto.request.RecordSlaEventRequest;
import com.ccadro.payment.dto.request.SettleContractRequest;
import com.ccadro.payment.dto.request.SignContractRequest;
import com.ccadro.payment.dto.response.B2bContractResponse;
import com.ccadro.payment.dto.response.ContractSlaEventResponse;
import com.ccadro.payment.service.ContractApplicationService;
import com.ccadro.payment.service.ContractService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/contracts")
@RequiredArgsConstructor
@Tag(
        name = "B2B Contracts & SLA Settlement",
        description = "Quản lý hợp đồng khung MSA, hợp đồng chuyến điện tử, thẩm định hợp đồng & đối soát SLA/ePOD")
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContractController {
    ContractApplicationService application;

    ContractService contractService;

    @GetMapping
    @Operation(summary = "Danh sách hợp đồng B2B (Elastic search ?q=, Xóa mềm & lọc)")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<List<B2bContractResponse>> getContracts(
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String contractType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String shipmentCode,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                application.getContracts(customerId, contractType, status, shipmentCode, q, includeDeleted, caller));
    }

    @DeleteMapping("/{contractNumber}")
    @Operation(summary = "Xóa mềm hợp đồng B2B")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<B2bContractResponse> softDeleteContract(
            @PathVariable String contractNumber, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã xóa mềm hợp đồng B2B", contractService.softDeleteContract(contractNumber, caller.username()));
    }

    @PostMapping("/{contractNumber}/restore")
    @Operation(summary = "Khôi phục hợp đồng B2B đã xóa mềm")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<B2bContractResponse> restoreContract(@PathVariable String contractNumber) {
        return ApiResponse.success("Đã khôi phục hợp đồng B2B", contractService.restoreContract(contractNumber));
    }

    @GetMapping("/{contractNumber}")
    @Operation(summary = "Xem chi tiết hợp đồng theo mã hợp đồng")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<B2bContractResponse> getContract(
            @PathVariable String contractNumber, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getContract(contractNumber, caller));
    }

    @GetMapping("/{contractNumber}/events")
    @Operation(summary = "Lịch sử sự kiện SLA, ký số & đối soát ePOD của hợp đồng")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<List<ContractSlaEventResponse>> getContractEvents(
            @PathVariable String contractNumber, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getContractEvents(contractNumber, caller));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Khởi tạo hợp đồng khung MSA hoặc hợp đồng chuyến điện tử")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<B2bContractResponse> createContract(
            @Valid @RequestBody CreateContractRequest request, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã khởi tạo hợp đồng điện tử B2B", application.createContract(request, caller));
    }

    @PostMapping("/{contractNumber}/sign")
    @Operation(summary = "Nộp hồ sơ qua quy trình thẩm định")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<B2bContractResponse> signContract(
            @PathVariable String contractNumber, @RequestBody(required = false) SignContractRequest request) {
        return ApiResponse.success(
                "Đã ký số kích hoạt hợp đồng", contractService.signContract(contractNumber, request));
    }

    @PostMapping("/{contractNumber}/sla-events")
    @Operation(
            summary =
                    "Ghi nhận sự kiện giám sát SLA (đạt chuẩn hoặc vi phạm nhiệt độ/lộ trình) và tự động tính giảm trừ")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<B2bContractResponse> recordSlaEvent(
            @PathVariable String contractNumber, @Valid @RequestBody RecordSlaEventRequest request) {
        return ApiResponse.success(
                "Đã cập nhật sự kiện SLA vào hợp đồng", contractService.recordSlaEvent(contractNumber, request));
    }

    @PostMapping("/{contractNumber}/settle-epod")
    @Operation(summary = "Nghiệm thu ePOD & chốt đối soát SLA đồng bộ sang hóa đơn thanh toán")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<B2bContractResponse> settleContractWithEpod(
            @PathVariable String contractNumber, @RequestBody(required = false) SettleContractRequest request) {
        return ApiResponse.success(
                "Đã nghiệm thu ePOD & chốt đối soát hợp đồng",
                contractService.settleContractWithEpod(contractNumber, request));
    }
}
