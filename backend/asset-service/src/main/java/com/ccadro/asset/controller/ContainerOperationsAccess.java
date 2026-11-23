package com.ccadro.asset.controller;

import java.util.Arrays;
import java.util.Set;

final class ContainerOperationsAccess {
    private static final Set<String> PROFILES = Set.of("ROLE_ADMIN", "ROLE_OPERATOR", "ROLE_DISPATCHER", "ROLE_SAFETY_MANAGER");

    private ContainerOperationsAccess() {}

    static boolean allows(String scope) {
        return scope != null && Arrays.stream(scope.split("\\s+")).anyMatch(PROFILES::contains);
    }
}
