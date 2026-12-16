package com.ccadro.identity.controller;

import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.AuthenticationRequest;
import com.ccadro.identity.dto.request.ChangePasswordRequest;
import com.ccadro.identity.dto.request.IntrospectRequest;
import com.ccadro.identity.dto.request.LogoutRequest;
import com.ccadro.identity.dto.request.RefreshTokenRequest;
import com.ccadro.identity.dto.request.RegisterCustomerRequest;
import com.ccadro.identity.dto.response.AuthenticationResponse;
import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.dto.response.UserSessionResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.security.RefreshTokenCookie;
import com.ccadro.identity.service.AuthenticationService;
import com.ccadro.identity.service.BrowserSessionService;
import com.ccadro.identity.service.ChatDirectoryService;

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
        name = "Authentication & Authorization",
        description = "Quản lý phiên đăng nhập, Access/Refresh Token Rotation, Redis/MySQL Blacklist và thẩm định JWT")
public class AuthController {
    AuthenticationService authenticationService;
    BrowserSessionService browserSessions;
    ChatDirectoryService directory;
    RefreshTokenCookie cookies;

    @PostMapping("/token")
    @Operation(
            summary = "Đăng nhập và lấy cặp Access + Refresh Token",
            description =
                    "Cấp Access JWT ngắn hạn (15p) và Refresh Token (7 ngày) gắn HttpOnly Cookie + bảng user_sessions")
    public ApiResponse<AuthenticationResponse> authenticate(
            @RequestBody @Valid AuthenticationRequest request,
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String previousCookieRefreshToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String previousAuthorizationHeader,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        var result = browserSessions.login(
                request,
                previousCookieRefreshToken,
                previousAuthorizationHeader,
                userAgent,
                httpRequest.getRemoteAddr());
        cookies.issue(httpRequest, httpResponse, result.getRefreshToken());
        return ApiResponse.success(result);
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Xoay vòng Refresh Token & cấp Access Token mới",
            description = "Refresh Token Rotation + Phát hiện tái sử dụng Token cũ (Reuse Detection)")
    public ApiResponse<AuthenticationResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String cookieRefreshToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        var result = browserSessions.refresh(
                cookieRefreshToken, authorizationHeader, userAgent, httpRequest.getRemoteAddr());
        cookies.issue(httpRequest, httpResponse, result.getRefreshToken());
        return ApiResponse.success(result);
    }

    @PostMapping("/introspect")
    @Operation(
            summary = "Kiểm tra tính hợp lệ của Token",
            description = "Thẩm định chữ ký số, hạn dùng, Redis Hot-Blacklist & MySQL invalidated_tokens")
    public ApiResponse<IntrospectResponse> introspect(@RequestBody IntrospectRequest request) {
        var result = authenticationService.introspect(request);
        return ApiResponse.success(result);
    }

    /** Minimal authenticated directory: no email, phone, password hash or identity documents. */
    @GetMapping("/chat-directory")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<java.util.List<java.util.Map<String, String>>> chatDirectory() {
        return ApiResponse.success(directory.listActiveAccounts());
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Đăng xuất tài khoản",
            description =
                    "Đưa Access JWT JTI vào Redis Blacklist + bảng invalidated_tokens và thu hồi Session/Refresh Token")
    public ApiResponse<Void> logout(
            @RequestBody(required = false) LogoutRequest request,
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String cookieRefreshToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse)
            throws java.text.ParseException, com.nimbusds.jose.JOSEException {
        browserSessions.logout(request, cookieRefreshToken, authorizationHeader);
        cookies.clear(httpRequest, httpResponse);
        return ApiResponse.success(null);
    }

    @PostMapping("/logout-all")
    @Operation(
            summary = "Đăng xuất khỏi tất cả thiết bị",
            description = "Thu hồi toàn bộ user_sessions và đánh dấu revoked_before trên Redis cho tài khoản hiện tại")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<Void> logoutAll(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        authenticationService.revokeAllSessionsForUser(caller.username(), "USER_LOGOUT_ALL");
        cookies.clear(httpRequest, httpResponse);
        return ApiResponse.success(null);
    }

    @GetMapping("/sessions")
    @Operation(
            summary = "Danh sách phiên đăng nhập đang hoạt động",
            description = "Hiển thị thiết bị, IP và hạn phiên của tài khoản đang đăng nhập")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<List<UserSessionResponse>> listSessions(@AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success(authenticationService.listActiveSessions(caller.username(), caller.sessionId()));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @Operation(
            summary = "Thu hồi 1 phiên thiết bị cụ thể",
            description = "Đăng xuất từ xa phiên làm việc theo sessionId và đẩy sang Redis blacklist")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<Void> revokeSession(
            @PathVariable UUID sessionId, @AuthenticationPrincipal IdentityPrincipal caller) {
        authenticationService.revokeSingleSession(caller.username(), sessionId);
        return ApiResponse.success(null);
    }

    @PostMapping("/register")
    @Operation(
            summary = "Đăng ký tài khoản Khách hàng B2B",
            description = "Mở tài khoản CUSTOMER mới (luôn khóa cứng quyền CUSTOMER, mã hóa BCrypt và cấp cặp Token)")
    public ApiResponse<AuthenticationResponse> registerCustomer(
            @RequestBody @Valid RegisterCustomerRequest request,
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String previousCookieRefreshToken,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String previousAuthorizationHeader,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        var result = browserSessions.register(
                request,
                previousCookieRefreshToken,
                previousAuthorizationHeader,
                userAgent,
                httpRequest.getRemoteAddr());
        cookies.issue(httpRequest, httpResponse, result.getRefreshToken());
        return ApiResponse.success(result);
    }

    @PostMapping("/change-password")
    @Operation(
            summary = "Đổi mật khẩu tài khoản đang đăng nhập",
            description = "Xác thực mật khẩu hiện tại, cập nhật BCrypt hash và thu hồi toàn bộ phiên cũ qua Redis + DB")
    @PreAuthorize(IdentityAccess.AUTHENTICATED)
    public ApiResponse<Void> changePassword(
            @RequestBody @Valid ChangePasswordRequest request, @AuthenticationPrincipal IdentityPrincipal caller) {
        authenticationService.changePassword(caller.username(), request);
        return ApiResponse.success(null);
    }
}
