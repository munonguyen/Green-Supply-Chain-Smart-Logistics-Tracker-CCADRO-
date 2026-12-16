package com.ccadro.identity.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.HubAccountStatusRequest;
import com.ccadro.identity.dto.request.ProvisionHubAccountRequest;
import com.ccadro.identity.dto.response.HubIamAccountResponse;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.mapper.HubIamAccountMapper;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.HubIamAccountService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Hub Shipper IAM & Security Audit",
        description =
                "Kho tài khoản chuyên biệt hub_iam.hub_accounts, phân quyền role Trụ sở/Shipper & nhật ký kiểm toán bảo mật")
@PreAuthorize(IdentityAccess.HUB_READ)
public class HubIamController {

    HubIamAccountService hubIamAccountService;
    HubIamAccountMapper accountMapper;

    @GetMapping("/hub-accounts")
    @Operation(summary = "Danh sách tài khoản trong kho hub_iam theo Trụ sở (Tìm kiếm ?q= & Xóa mềm)")
    public ApiResponse<List<HubIamAccountResponse>> getHubAccounts(
            @RequestParam(required = false) String hubCode,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                hubIamAccountService.getAccountsByHubScope(hubCode, q, includeDeleted, caller).stream()
                        .map(accountMapper::toResponse)
                        .toList());
    }

    @DeleteMapping("/hub-accounts/{username}")
    @Operation(summary = "Xóa mềm tài khoản Trụ sở khỏi kho hub_iam")
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public ApiResponse<HubIamAccountResponse> softDeleteHubAccount(
            @PathVariable String username, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã xóa mềm tài khoản Trụ sở @" + username,
                accountMapper.toResponse(hubIamAccountService.softDeleteAccount(username, caller)));
    }

    @PostMapping("/hub-accounts/{username}/restore")
    @Operation(summary = "Khôi phục tài khoản Trụ sở đã xóa mềm")
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public ApiResponse<HubIamAccountResponse> restoreHubAccount(
            @PathVariable String username, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã khôi phục tài khoản Trụ sở @" + username,
                accountMapper.toResponse(hubIamAccountService.restoreAccount(username, caller)));
    }

    @PostMapping("/hub-accounts")
    @Operation(summary = "Cấp tài khoản mới vào kho hub_iam với mật khẩu BCrypt & cô lập Trụ sở")
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public ApiResponse<HubIamAccountResponse> provisionHubAccount(
            @RequestBody @Valid ProvisionHubAccountRequest request, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(accountMapper.toResponse(hubIamAccountService.provisionAccount(request, caller)));
    }

    @PatchMapping("/hub-accounts/{username}/status")
    @Operation(summary = "Khóa hoặc mở khóa tài khoản trong kho hub_iam")
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public ApiResponse<HubIamAccountResponse> updateHubAccountStatus(
            @PathVariable String username,
            @Valid @RequestBody HubAccountStatusRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                accountMapper.toResponse(hubIamAccountService.toggleStatus(username, request.status(), caller)));
    }

    @GetMapping("/hub-audit-logs")
    @Operation(summary = "Nhật ký kiểm toán bảo mật đăng nhập & truy cập Trụ sở")
    public ApiResponse<List<HubAuthAuditLog>> getHubAuthAuditLogs(
            @RequestParam(required = false) String hubCode, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(hubIamAccountService.getAuditLogs(hubCode, caller));
    }
}
