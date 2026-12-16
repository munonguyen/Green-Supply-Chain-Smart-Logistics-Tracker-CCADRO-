package com.ccadro.identity.security;

import org.springframework.security.access.AccessDeniedException;

/** Data boundary, applied in addition to the endpoint's role policy. */
public final class HubScopePolicy {
    private HubScopePolicy() {}

    public static String resolve(String requested, IdentityPrincipal caller) {
        if (caller.isAdmin()) {
            return requested == null || requested.isBlank() || "ALL".equalsIgnoreCase(requested)
                    ? null
                    : requested.trim();
        }
        String assigned = caller.hubCode();
        if (assigned == null
                || assigned.isBlank()
                || (requested != null
                        && !requested.isBlank()
                        && !requested.trim().equalsIgnoreCase(assigned.trim()))) {
            throw new AccessDeniedException("Không được truy cập Trụ sở khác");
        }
        return assigned.trim();
    }
}
