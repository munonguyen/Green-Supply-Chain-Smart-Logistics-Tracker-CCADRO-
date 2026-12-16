package com.ccadro.identity.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.JobApplicationDecisionRequest;
import com.ccadro.identity.dto.request.JobApplicationStageRequest;
import com.ccadro.identity.dto.response.JobApplicationApproveResponse;
import com.ccadro.identity.dto.response.JobApplicationResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.JobApplicationService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/applications")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Recruitment & Onboarding Approval",
        description =
                "Xác nhận đơn xin việc, sát hạch lái thử & tiếp nhận nhân sự (Admin / Reviewer / Safety / Hub Manager)")
@PreAuthorize(IdentityAccess.RECRUITMENT)
public class JobApplicationController {

    JobApplicationService jobApplicationService;

    @GetMapping
    @Operation(summary = "Danh sách hồ sơ ứng tuyển (?q=, ?roleCode=, ?status=, ?branchId=)")
    public ApiResponse<List<JobApplicationResponse>> getApplications(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID branchId) {
        return ApiResponse.success(jobApplicationService.getApplications(q, roleCode, status, branchId));
    }

    @PatchMapping("/{id}/stage")
    @Operation(summary = "Chuyển bước quy trình (Sơ loại / Phỏng vấn & Lái thử / Thẩm định Compliance)")
    public ApiResponse<JobApplicationResponse> advanceStage(
            @PathVariable UUID id,
            @Valid @RequestBody JobApplicationStageRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã cập nhật tiến độ hồ sơ ứng tuyển",
                jobApplicationService.advanceStage(id, request, caller.username()));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Xác nhận tiếp nhận & tự động khởi tạo StaffProfile + Tài khoản IAM (+ Driver)")
    @PreAuthorize(IdentityAccess.RECRUITMENT_APPROVE)
    public ApiResponse<JobApplicationApproveResponse> approveAndOnboard(
            @PathVariable UUID id,
            @RequestBody(required = false) JobApplicationDecisionRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã xác nhận tiếp nhận & khởi tạo tài khoản nhân sự thành công",
                jobApplicationService.approveAndOnboard(id, request, caller.username()));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Từ chối hồ sơ ứng tuyển")
    public ApiResponse<JobApplicationResponse> rejectApplication(
            @PathVariable UUID id,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã từ chối hồ sơ ứng tuyển", jobApplicationService.rejectApplication(id, reason, caller.username()));
    }
}
