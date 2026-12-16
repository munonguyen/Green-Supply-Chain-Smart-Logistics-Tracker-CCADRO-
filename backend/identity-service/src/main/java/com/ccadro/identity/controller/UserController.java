package com.ccadro.identity.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.ResetPasswordRequest;
import com.ccadro.identity.dto.request.UserCreationRequest;
import com.ccadro.identity.dto.request.UserUpdateRequest;
import com.ccadro.identity.dto.response.UserResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.UserService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "User Management", description = "Quản lý danh sách tài khoản người dùng và gán vai trò")
@PreAuthorize(IdentityAccess.ADMIN)
public class UserController {
    UserService userService;

    @PostMapping
    @Operation(summary = "Tạo mới tài khoản", description = "Đăng ký tài khoản người dùng mới và chỉ định vai trò")
    public ApiResponse<UserResponse> createUser(@RequestBody @Valid UserCreationRequest request) {
        return ApiResponse.success(userService.createUser(request));
    }

    @GetMapping
    @Operation(
            summary = "Lấy danh sách tài khoản; danh bạ tối thiểu cho điều vận",
            description = "Tra cứu tài khoản người dùng với tìm kiếm đa trường không dấu và chế độ xem thùng rác")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public ApiResponse<?> getUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(userService.getVisibleUsers(q, includeDeleted, caller));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem thông tin người dùng theo ID", description = "Tra cứu chi tiết tài khoản theo UUID")
    @PreAuthorize("hasRole('ADMIN') or @identityAuthorization.isUser(#id, authentication.name)")
    public ApiResponse<UserResponse> getUser(@PathVariable UUID id) {
        UserResponse result = userService.getUser(id);
        return ApiResponse.success(result);
    }

    @GetMapping("/me")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<UserResponse> getOwnProfile(@AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(userService.getUserByUsername(caller.username()));
    }

    @PutMapping("/me")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<UserResponse> updateOwnProfile(
            @Valid @RequestBody UserUpdateRequest input, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(userService.updateOwnProfile(caller.username(), input));
    }

    @GetMapping("/username/{username}")
    @Operation(
            summary = "Xem thông tin người dùng theo username",
            description = "Tra cứu chi tiết tài khoản theo tên đăng nhập")
    @PreAuthorize("hasRole('ADMIN') or #username == authentication.name")
    public ApiResponse<UserResponse> getUserByUsername(@PathVariable String username) {
        return ApiResponse.success(userService.getUserByUsername(username));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Cập nhật hồ sơ chi tiết User, thông tin Công ty & Phân quyền",
            description = "Admin cập nhật họ tên, liên hệ, chức vụ, công ty B2B, hub và vai trò")
    public ApiResponse<UserResponse> updateUser(
            @PathVariable UUID id,
            @RequestBody @Valid UserUpdateRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã cập nhật hồ sơ người dùng & công ty", userService.updateUser(id, request, caller.username()));
    }

    @PostMapping("/{id}/unlock")
    @Operation(summary = "Mở khóa tài khoản bị khóa brute-force hoặc khóa quản trị")
    public ApiResponse<UserResponse> unlockUser(
            @PathVariable UUID id, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success("Đã mở khóa tài khoản thành công", userService.unlockUser(id, caller.username()));
    }

    @PostMapping("/{id}/reset-password")
    @Operation(summary = "Admin đặt lại mật khẩu cho người dùng")
    public ApiResponse<UserResponse> resetUserPassword(
            @PathVariable UUID id,
            @RequestBody @Valid ResetPasswordRequest request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã đặt lại mật khẩu tài khoản",
                userService.resetUserPassword(id, request.getNewPassword(), caller.username()));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Xóa mềm tài khoản người dùng",
            description = "Đánh dấu is_deleted = true để lưu trữ kiểm toán, không xóa vật lý khỏi DB")
    public ApiResponse<UserResponse> softDeleteUser(
            @PathVariable UUID id, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(
                "Đã xóa mềm tài khoản người dùng", userService.softDeleteUser(id, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(
            summary = "Khôi phục tài khoản đã xóa mềm",
            description = "Khôi phục tài khoản từ trạng thái xóa mềm về ACTIVE")
    public ApiResponse<UserResponse> restoreUser(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục tài khoản", userService.restoreUser(id));
    }
}
