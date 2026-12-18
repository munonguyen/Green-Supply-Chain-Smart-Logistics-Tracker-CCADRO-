package com.ccadro.identity.security;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import com.ccadro.identity.dto.request.IntrospectRequest;
import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.service.AuthenticationService;

import lombok.RequiredArgsConstructor;

/** Authentication only. Endpoint authorization belongs to method security. */
@RequiredArgsConstructor
public class IdentityAuthenticationFilter extends OncePerRequestFilter {
    private final AuthenticationService authentication;
    private final SecurityErrorHandler errors;
    private final RequestAttributeSecurityContextRepository contexts;
    public static final Set<String> PUBLIC_AUTH = Set.of(
            "/api/v1/auth/token",
            "/api/v1/auth/refresh",
            "/api/v1/auth/introspect",
            "/api/v1/auth/logout",
            "/api/v1/auth/register");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) path = request.getRequestURI();
        return "OPTIONS".equals(request.getMethod())
                || !path.startsWith("/api/v1/")
                || path.equals("/api/v1/health")
                || path.equals("/api/v1/careers")
                || path.startsWith("/api/v1/careers/")
                || ("POST".equals(request.getMethod()) && PUBLIC_AUTH.contains(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null
                || !header.startsWith("Bearer ")
                || header.substring(7).isBlank()) {
            errors.write(response, 401);
            return;
        }
        IntrospectResponse claims;
        try {
            claims = authentication.introspect(IntrospectRequest.builder()
                    .token(header.substring(7).trim())
                    .build());
        } catch (RuntimeException exception) {
            errors.write(response, 401);
            return;
        }
        if (claims == null
                || !claims.isValid()
                || claims.getUsername() == null
                || claims.getUsername().isBlank()) {
            errors.write(response, 401);
            return;
        }
        IdentityPrincipal principal = IdentityPrincipal.from(claims);
        if (principal.hasAuthority(PasswordSetupAccess.AUTHORITY)
                && !PasswordSetupAccess.allows(request.getMethod(), request.getRequestURI())) {
            errors.write(response, 403);
            return;
        }
        var authorities = principal.authorities().stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
        contexts.saveContext(context, request, response);
        SecurityContextHolder.setContext(context);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
