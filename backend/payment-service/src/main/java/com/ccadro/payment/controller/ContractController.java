package com.ccadro.payment.controller;

import com.ccadro.payment.dto.ApiResponse;
import com.ccadro.payment.dto.request.CreateContractRequest;
import com.ccadro.payment.dto.request.RecordSlaEventRequest;
import com.ccadro.payment.dto.request.SettleContractRequest;
import com.ccadro.payment.dto.request.SignContractRequest;
import com.ccadro.payment.dto.response.B2bContractResponse;
import com.ccadro.payment.dto.response.ContractSlaEventResponse;
import com.ccadro.payment.service.ContractService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/contracts")
@RequiredArgsConstructor
@Tag(name = "B2B Contracts & SLA Settlement", description = "Quản lý hợp đồng khung MSA, hợp đồng chuyến điện tử, thẩm định hợp đồng & đối soát SLA/ePOD")
public class ContractController {

    private final ContractService contractService;
    private final com.ccadro.payment.service.FinancialActorAccess access;

    @GetMapping
    @Operation(summary = "Danh sách hợp đồng B2B (Elastic search ?q=, Xóa mềm & lọc)")
    public ApiResponse<List<B2bContractResponse>> getContracts(
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String contractType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String shipmentCode,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
        @RequestHeader("X-Auth-Username") String actor,@RequestHeader("X-Auth-Scope") String scope
    ) {
        customerId=access.effectiveCustomer(customerId,actor,scope);
        return ApiResponse.success(contractService.getContracts(customerId, contractType, status, shipmentCode, q, includeDeleted));
    }

    @DeleteMapping("/{contractNumber}")
    @Operation(summary = "Xóa mềm hợp đồng B2B")
    public ApiResponse<B2bContractResponse> softDeleteContract(
            @PathVariable String contractNumber,
            @RequestHeader("X-Auth-Username") String callerUsername,
            @RequestHeader("X-Auth-Scope") String scope
    ) {
        access.requireAdmin(scope);
        return ApiResponse.success("Đã xóa mềm hợp đồng B2B", contractService.softDeleteContract(contractNumber, callerUsername));
    }

    @PostMapping("/{contractNumber}/restore")
    @Operation(summary = "Khôi phục hợp đồng B2B đã xóa mềm")
    public ApiResponse<B2bContractResponse> restoreContract(@PathVariable String contractNumber,
        @RequestHeader("X-Auth-Scope") String scope) {
        access.requireAdmin(scope);
        return ApiResponse.success("Đã khôi phục hợp đồng B2B", contractService.restoreContract(contractNumber));
    }

    @GetMapping("/{contractNumber}")
    @Operation(summary = "Xem chi tiết hợp đồng theo mã hợp đồng")
    public ApiResponse<B2bContractResponse> getContract(@PathVariable String contractNumber,
        @RequestHeader("X-Auth-Username") String actor,@RequestHeader("X-Auth-Scope") String scope) {
        access.requireCustomer(contractService.getContract(contractNumber).getCustomerId(),actor,scope);
        return ApiResponse.success(contractService.getContract(contractNumber));
    }

    @GetMapping("/{contractNumber}/events")
    @Operation(summary = "Lịch sử sự kiện SLA, ký số & đối soát ePOD của hợp đồng")
    public ApiResponse<List<ContractSlaEventResponse>> getContractEvents(@PathVariable String contractNumber,
        @RequestHeader("X-Auth-Username") String actor,@RequestHeader("X-Auth-Scope") String scope) {
        access.requireCustomer(contractService.getContract(contractNumber).getCustomerId(),actor,scope);
        return ApiResponse.success(contractService.getContractEvents(contractNumber));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Khởi tạo hợp đồng khung MSA hoặc hợp đồng chuyến điện tử")
    public ApiResponse<B2bContractResponse> createContract(@Valid @RequestBody CreateContractRequest request,
        @RequestHeader("X-Auth-Username") String actor,@RequestHeader("X-Auth-Scope") String scope) {
        access.requireCustomer(request.getCustomerId(),actor,scope);
        return ApiResponse.success("Đã khởi tạo hợp đồng điện tử B2B", contractService.createContract(request));
    }

    @PostMapping("/{contractNumber}/sign")
    @Operation(summary = "Nộp hồ sơ qua quy trình thẩm định")
    public ApiResponse<B2bContractResponse> signContract(
            @PathVariable String contractNumber,
            @RequestBody(required = false) SignContractRequest request
    ) {
        return ApiResponse.success("Đã ký số kích hoạt hợp đồng", contractService.signContract(contractNumber, request));
    }

    @PostMapping("/{contractNumber}/sla-events")
    @Operation(summary = "Ghi nhận sự kiện giám sát SLA (đạt chuẩn hoặc vi phạm nhiệt độ/lộ trình) và tự động tính giảm trừ")
    public ApiResponse<B2bContractResponse> recordSlaEvent(
            @PathVariable String contractNumber,
            @Valid @RequestBody RecordSlaEventRequest request,
        @RequestHeader("X-Auth-Scope") String scope
    ) {
        access.requireAdmin(scope);
        return ApiResponse.success("Đã cập nhật sự kiện SLA vào hợp đồng", contractService.recordSlaEvent(contractNumber, request));
    }

    @PostMapping("/{contractNumber}/settle-epod")
    @Operation(summary = "Nghiệm thu ePOD & chốt đối soát SLA đồng bộ sang hóa đơn thanh toán")
    public ApiResponse<B2bContractResponse> settleContractWithEpod(
            @PathVariable String contractNumber,
            @RequestBody(required = false) SettleContractRequest request,
        @RequestHeader("X-Auth-Scope") String scope
    ) {
        access.requireAdmin(scope);
        return ApiResponse.success("Đã nghiệm thu ePOD & chốt đối soát hợp đồng", contractService.settleContractWithEpod(contractNumber, request));
    }
}

