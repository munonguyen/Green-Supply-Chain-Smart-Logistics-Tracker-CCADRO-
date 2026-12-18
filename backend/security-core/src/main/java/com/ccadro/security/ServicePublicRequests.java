package com.ccadro.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.web.util.matcher.RequestMatcher;

/** Only provider-signed/device-signed ingress is anonymous; its domain verifier still runs. */
public class ServicePublicRequests implements RequestMatcher {
    private final String application;

    public ServicePublicRequests(String application) {
        this.application = application;
    }

    @Override
    public boolean matches(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) return false;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return ("asset-service".equals(application) && path.matches("/api/v1/assets/device-ingest/[^/]+"))
                || ("payment-service".equals(application) && path.matches("/api/v1/payments/webhook/[^/]+"));
    }
}
