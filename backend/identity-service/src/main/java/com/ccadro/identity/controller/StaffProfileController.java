package com.ccadro.identity.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.StaffProfileRequest;
import com.ccadro.identity.dto.request.StaffVerificationRequest;
import com.ccadro.identity.dto.response.RoleStaffSummaryResponse;
import com.ccadro.identity.dto.response.StaffProfileResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.StaffProfileService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/staff")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Staff Directory by Role",
        description = "Quản lý danh sách nhân viên theo từng vai trò chuyên môn & chi nhánh trực thuộc")
@PreAuthorize(IdentityAccess.ADMIN)
public class StaffProfileController {

    StaffProfileService staffProfileService;

    @GetMapping
    @Operation(
            summary =
                    "Danh sách nhân viên (lọc ?roleCode=, ?staffCategory=, ?verificationStatus=, ?branchId=, ?status=, Tìm kiếm ?q=)")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public ApiResponse<List<StaffProfileResponse>> getStaff(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) String staffCategory,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(staffProfileService.getStaff(
                q, roleCode, staffCategory, verificationStatus, branchId, status, includeDeleted));
    }

    @GetMapping("/summary-by-role")
    @Operation(summary = "Thống kê số lượng nhân sự và quỹ lương theo từng vai trò")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public ApiResponse<List<RoleStaffSummaryResponse>> getRoleSummaries() {
        return ApiResponse.success(staffProfileService.getRoleSummaries());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết hồ sơ nhân viên")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public ApiResponse<StaffProfileResponse> getStaffById(@PathVariable UUID id) {
        return ApiResponse.success(staffProfileService.getStaffById(id));
    }

    @PostMapping
    @Operation(summary = "Tạo mới hồ sơ nhân viên theo vai trò & chi nhánh")
    public ApiResponse<StaffProfileResponse> createStaff(@Valid @RequestBody StaffProfileRequest request) {
        return ApiResponse.success("Đã tạo hồ sơ nhân viên thành công", staffProfileService.createStaff(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật hồ sơ, vai trò hoặc điều chuyển chi nhánh nhân viên")
    public ApiResponse<StaffProfileResponse> updateStaff(
            @PathVariable UUID id, @Valid @RequestBody StaffProfileRequest request) {
        return ApiResponse.success("Đã cập nhật hồ sơ nhân viên", staffProfileService.updateStaff(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm hồ sơ nhân viên")
    public ApiResponse<StaffProfileResponse> softDeleteStaff(
            @PathVariable UUID id, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã xóa mềm hồ sơ nhân viên", staffProfileService.softDeleteStaff(id, caller.username()));
    }

    @PostMapping("/{id}/verify")
    @Operation(summary = "Kiểm duyệt hồ sơ nghiệp vụ nhân viên Lái xe / Kiểm soát")
    @PreAuthorize(IdentityAccess.COMPLIANCE)
    public ApiResponse<StaffProfileResponse> verifyStaff(
            @PathVariable UUID id,
            @Valid @RequestBody StaffVerificationRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã cập nhật kết quả kiểm duyệt nghiệp vụ",
                staffProfileService.verifyStaff(id, request, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Khôi phục hồ sơ nhân viên đã xóa mềm")
    public ApiResponse<StaffProfileResponse> restoreStaff(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục hồ sơ nhân viên", staffProfileService.restoreStaff(id));
    }
}
