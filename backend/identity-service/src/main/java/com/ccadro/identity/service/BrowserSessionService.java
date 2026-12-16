package com.ccadro.identity.service;

import org.springframework.stereotype.Service;

import com.ccadro.identity.dto.request.*;
import com.ccadro.identity.dto.response.AuthenticationResponse;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/** Coordinates browser session changes; refresh credentials are supplied by the cookie adapter only. */
@Service
@RequiredArgsConstructor
public class BrowserSessionService {
    private final AuthenticationService authentication;

    public AuthenticationResponse login(
            AuthenticationRequest request,
            String previousCookie,
            String previousAuthorization,
            String userAgent,
            String clientIp) {
        var result = authentication.authenticate(request, userAgent, clientIp);
        revokePrevious(previousCookie, previousAuthorization);
        return result;
    }

    public AuthenticationResponse register(
            RegisterCustomerRequest request,
            String previousCookie,
            String previousAuthorization,
            String userAgent,
            String clientIp) {
        var result = authentication.registerCustomer(request, userAgent, clientIp);
        revokePrevious(previousCookie, previousAuthorization);
        return result;
    }

    public AuthenticationResponse refresh(
            String refreshCookie, String authorization, String userAgent, String clientIp) {
        if (refreshCookie == null || refreshCookie.isBlank()) throw new AppException(ErrorCode.UNAUTHENTICATED);
        var result = authentication.refreshAccessToken(
                RefreshTokenRequest.builder().refreshToken(refreshCookie).build(), userAgent, clientIp);
        String access = accessToken(authorization);
        if (access != null) authentication.blacklistPreviousAccessTokenOnRotation(access, "TOKEN_REFRESH_ROTATED");
        return result;
    }

    public void logout(LogoutRequest input, String refreshCookie, String authorization)
            throws java.text.ParseException, com.nimbusds.jose.JOSEException {
        String access = input == null ? null : input.getToken();
        if (access == null || access.isBlank()) access = accessToken(authorization);
        authentication.logout(LogoutRequest.builder()
                .token(access)
                .refreshToken(refreshCookie)
                .build());
    }

    private void revokePrevious(String cookie, String authorization) {
        String access = accessToken(authorization);
        if (access == null && (cookie == null || cookie.isBlank())) return;
        try {
            authentication.logout(
                    LogoutRequest.builder().token(access).refreshToken(cookie).build());
        } catch (Exception ignored) {
            // An expired previous session must not revoke or prevent the newly issued session.
        }
    }

    private static String accessToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return null;
        String token = authorization.substring(7).trim();
        return token.isBlank() ? null : token;
    }
}
