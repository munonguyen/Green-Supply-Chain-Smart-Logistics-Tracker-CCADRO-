package com.ccadro.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class ServiceAuthenticationFilter extends OncePerRequestFilter {
    private final AuthenticationManager authentication;
    private final ServiceSecurityErrors errors;
    private final ServicePublicRequests publicRequests;
    private final byte[] internalToken;

    public ServiceAuthenticationFilter(
            AuthenticationManager authentication,
            ServiceSecurityErrors errors,
            ServicePublicRequests publicRequests,
            String internalToken) {
        this.authentication = authentication;
        this.errors = errors;
        this.publicRequests = publicRequests;
        this.internalToken = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return "OPTIONS".equals(request.getMethod())
                || publicRequests.matches(request)
                || !(path.startsWith("/api/v1/") || path.equals("/internal") || path.startsWith("/internal/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        Authentication verified;
        var headers = Collections.list(request.getHeaders("Authorization"));
        try {
            if (!headers.isEmpty()) {
                String header = headers.get(0);
                if (headers.size() != 1
                        || !header.regionMatches(true, 0, "Bearer ", 0, 7)
                        || header.length() > 8192
                        || header.substring(7).isBlank()) {
                    errors.write(response, 401);
                    return;
                }
                verified = authentication.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                        "bearer", header.substring(7).trim()));
            } else {
                String supplied = request.getHeader("X-Internal-Token");
                if (internalToken.length == 0
                        || supplied == null
                        || !MessageDigest.isEqual(internalToken, supplied.getBytes(StandardCharsets.UTF_8))) {
                    errors.write(response, 401);
                    return;
                }
                verified = UsernamePasswordAuthenticationToken.authenticated(
                        ServiceActor.internalService(),
                        null,
                        java.util.List.of(new SimpleGrantedAuthority("INTERNAL_SERVICE")));
            }
        } catch (AuthenticationServiceException error) {
            errors.write(response, 503);
            return;
        } catch (AuthenticationException error) {
            errors.write(response, 401);
            return;
        }
        if (verified.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("PASSWORD_CHANGE_REQUIRED"))) {
            errors.write(response, 403);
            return;
        }
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(verified);
        SecurityContextHolder.setContext(context);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
