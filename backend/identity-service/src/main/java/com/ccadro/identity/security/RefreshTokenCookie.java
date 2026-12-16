package com.ccadro.identity.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenCookie {
    public static final String NAME = "ccadro_refresh_token";
    private static final long MAX_AGE_SECONDS = 7 * 24 * 3600L;
    private final boolean requireSecure;

    public RefreshTokenCookie(@Value("${ccadro.security.secure-cookies:false}") boolean requireSecure) {
        this.requireSecure = requireSecure;
    }

    public void issue(HttpServletRequest request, HttpServletResponse response, String token) {
        if (token != null) write(request, response, token, MAX_AGE_SECONDS);
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        write(request, response, "", 0);
    }

    private void write(HttpServletRequest request, HttpServletResponse response, String token, long maxAge) {
        var cookie = ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(requireSecure || request.isSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
