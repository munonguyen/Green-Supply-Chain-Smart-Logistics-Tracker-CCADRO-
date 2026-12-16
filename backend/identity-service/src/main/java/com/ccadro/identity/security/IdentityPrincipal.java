package com.ccadro.identity.security;

import java.security.Principal;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.ccadro.identity.dto.response.IntrospectResponse;

/** Identity verified against the current account and session, never forwarded request headers. */
public record IdentityPrincipal(
        String username, Set<String> authorities, String hubCode, String shipperCode, String sessionId)
        implements Principal {
    public IdentityPrincipal {
        Objects.requireNonNull(username);
        authorities = Set.copyOf(authorities);
    }

    public static IdentityPrincipal from(IntrospectResponse claims) {
        Set<String> authorities = Arrays.stream(
                        Objects.toString(claims.getScope(), "").split("\\s+"))
                .filter(value -> !value.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        return new IdentityPrincipal(
                claims.getUsername(),
                authorities,
                claims.getAssignedHubCode(),
                claims.getAssignedShipperCode(),
                claims.getSessionId());
    }

    @Override
    public String getName() {
        return username;
    }

    public boolean isAdmin() {
        return authorities.contains("ROLE_ADMIN");
    }

    public boolean hasAuthority(String authority) {
        return authorities.contains(authority);
    }
}
