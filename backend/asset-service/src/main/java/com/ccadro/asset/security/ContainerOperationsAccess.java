package com.ccadro.asset.security;

import java.util.Arrays;
import java.util.Set;

public final class ContainerOperationsAccess {
    private static final Set<String> PROFILES =
            Set.of("ROLE_ADMIN", "ROLE_OPERATOR", "ROLE_DISPATCHER", "ROLE_SAFETY_MANAGER");

    private ContainerOperationsAccess() {}

    public static boolean allows(String scope) {
        return scope != null && Arrays.stream(scope.split("\\s+")).anyMatch(PROFILES::contains);
    }
}
