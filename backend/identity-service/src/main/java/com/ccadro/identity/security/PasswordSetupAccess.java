package com.ccadro.identity.security;

import java.util.Set;

/** Request allowlist for a verified session that has not rotated its temporary password. */
public final class PasswordSetupAccess {
    public static final String AUTHORITY = "PASSWORD_CHANGE_REQUIRED";

    private PasswordSetupAccess() {}

    public static boolean allows(String method, String path) {
        return "GET".equals(method) && "/api/v1/users/me".equals(path)
                || "POST".equals(method)
                        && Set.of("/api/v1/auth/change-password", "/api/v1/auth/logout", "/api/v1/auth/logout-all")
                                .contains(path);
    }
}
