package com.ccadro.security;

import java.security.Principal;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Verified identity snapshot. Never contains a JWT or the internal credential. */
public record ServiceActor(
        String username,
        String email,
        String customerId,
        Set<String> authorities,
        String hubCode,
        String shipperCode,
        String sessionId,
        boolean internal)
        implements Principal {
    public ServiceActor {
        Objects.requireNonNull(username);
        authorities = Set.copyOf(authorities);
    }

    @Override
    public String getName() {
        return username;
    }

    public boolean hasRole(String role) {
        return authorities.contains("ROLE_" + role);
    }

    public boolean hasAuthority(String authority) {
        return authorities.contains(authority);
    }

    public String scope() {
        return authorities.stream().sorted().collect(Collectors.joining(" "));
    }

    public static ServiceActor from(IdentityIntrospectionClient.Claims claims) {
        Set<String> grants = Arrays.stream(Objects.toString(claims.scope(), "").split("\\s+"))
                .filter(value -> !value.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        return new ServiceActor(
                claims.username(),
                Objects.toString(claims.email(), ""),
                Objects.toString(claims.customerId(), ""),
                grants,
                claims.assignedHubCode(),
                claims.assignedShipperCode(),
                claims.sessionId(),
                false);
    }

    public static ServiceActor internalService() {
        return new ServiceActor("internal-service", "", "", Set.of("INTERNAL_SERVICE"), null, null, null, true);
    }
}
