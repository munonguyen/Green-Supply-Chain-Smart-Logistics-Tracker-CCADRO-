package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ccadro.identity.repository.*;
import com.ccadro.identity.security.HubScopePolicy;
import com.ccadro.identity.support.TestIdentities;

class HubIamScopePolicyTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void roleNameSubstringCannotGrantGlobalAdminAccessEvenWithAnAssignedHub() {
        var accounts = mock(HubIamAccountRepository.class);
        var target = new HubIamAccountService(
                accounts,
                mock(HubAuthAuditLogRepository.class),
                mock(UserRepository.class),
                mock(RoleRepository.class),
                mock(PasswordEncoder.class),
                mock(AuthenticationService.class));
        var caller = TestIdentities.actor("fake-admin", "ROLE_ADMINISTRATOR", "HUB-A");
        TestIdentities.authenticate(caller);
        var service = TestIdentities.secured(target);
        assertThrows(AccessDeniedException.class, () -> service.getAccountsByHubScope("HUB-A", caller));
        verifyNoInteractions(accounts);
    }

    @Test
    void hubDataBoundaryRejectsCrossHubRequestsAndUnassignedOperators() {
        var manager = TestIdentities.actor("manager", "ROLE_HUB_MANAGER", "HUB-A");
        assertEquals("HUB-A", HubScopePolicy.resolve(null, manager));
        assertEquals("HUB-A", HubScopePolicy.resolve("hub-a", manager));
        assertThrows(AccessDeniedException.class, () -> HubScopePolicy.resolve("HUB-B", manager));
        assertThrows(AccessDeniedException.class, () -> HubScopePolicy.resolve("ALL", manager));
        assertThrows(
                AccessDeniedException.class,
                () -> HubScopePolicy.resolve(null, TestIdentities.actor("operator", "ROLE_OPERATOR", null)));
        assertNull(HubScopePolicy.resolve("ALL", TestIdentities.actor("admin", "ROLE_ADMIN", null)));
    }
}
