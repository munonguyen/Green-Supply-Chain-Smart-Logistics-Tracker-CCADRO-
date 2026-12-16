package com.ccadro.identity.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.BranchRequest;
import com.ccadro.identity.dto.response.BranchResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.BranchService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/branches")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Branch & Hub Network Governance",
        description = "Quản lý danh sách Chi nhánh, Trụ sở vận hành & năng lực đội xe theo khu vực")
@PreAuthorize(IdentityAccess.ADMIN)
public class BranchController {

    BranchService branchService;

    @GetMapping
    @Operation(summary = "Danh sách chi nhánh vận hành (Tìm kiếm ?q=, lọc ?region=, ?includeDeleted=)")
    @PreAuthorize(IdentityAccess.BRANCH_READ)
    public ApiResponse<List<BranchResponse>> getBranches(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String region,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(branchService.getBranches(q, region, includeDeleted));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một chi nhánh")
    @PreAuthorize(IdentityAccess.BRANCH_READ)
    public ApiResponse<BranchResponse> getBranchById(@PathVariable UUID id) {
        return ApiResponse.success(branchService.getBranchById(id));
    }

    @PostMapping
    @Operation(summary = "Tạo mới chi nhánh vận hành")
    public ApiResponse<BranchResponse> createBranch(@Valid @RequestBody BranchRequest request) {
        return ApiResponse.success("Đã tạo chi nhánh mới thành công", branchService.createBranch(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật thông tin chi nhánh")
    public ApiResponse<BranchResponse> updateBranch(@PathVariable UUID id, @Valid @RequestBody BranchRequest request) {
        return ApiResponse.success("Đã cập nhật thông tin chi nhánh", branchService.updateBranch(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm chi nhánh")
    public ApiResponse<BranchResponse> softDeleteBranch(
            @PathVariable UUID id, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success("Đã xóa mềm chi nhánh", branchService.softDeleteBranch(id, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Khôi phục chi nhánh đã xóa mềm")
    public ApiResponse<BranchResponse> restoreBranch(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục chi nhánh", branchService.restoreBranch(id));
    }
}
