package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class PasswordSetupPolicyTest {
    @Test
    void setupScopeCannotKeepAdminOrOperationalPermissions() {
        for (String scope : new String[] {"PASSWORD_CHANGE_REQUIRED", "ROLE_ADMIN PASSWORD_CHANGE_REQUIRED"}) {
            assertTrue(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/users/me", HttpMethod.GET, scope, null));
            assertTrue(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/auth/change-password", HttpMethod.POST, scope, null));
            assertTrue(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/auth/logout-all", HttpMethod.POST, scope, null));
            assertFalse(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/assets/vehicles/page", HttpMethod.GET, scope, null));
            assertFalse(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/users/me", HttpMethod.PUT, scope, null));
            assertFalse(GatewayAuthorizationPolicy.isAuthorized(
                    "/api/v1", "/api/v1/users/me/extra", HttpMethod.GET, scope, null));
        }
    }
}
