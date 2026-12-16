package com.ccadro.identity.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.dto.response.UserResponse;
import com.ccadro.identity.support.IdentityWebSecurityTestSupport;

/** Real SecurityFilterChain + proxied controllers: calling a plain controller does not test annotations. */
class IdentityBoundaryTest extends IdentityWebSecurityTestSupport {
    @Test
    void forgedAdminHeaderWithoutTokenIsRejected() throws Exception {
        mvc.perform(get("/api/v1/users").header("X-Auth-Scope", "ROLE_ADMIN"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
        verifyNoInteractions(authentication, users);
    }

    @Test
    void customerCannotReadRoleCatalogEvenWithSpoofedHeaders() throws Exception {
        actor("customer", "ROLE_CUSTOMER");
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer valid").header("X-Auth-Scope", "ROLE_ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
        verifyNoInteractions(roles);
    }

    @Test
    void verifiedPrincipalReplacesForgedIdentityForOwnProfile() throws Exception {
        actor("customer", "ROLE_CUSTOMER");
        when(users.getUserByUsername("customer"))
                .thenReturn(UserResponse.builder().username("customer").build());
        mvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer valid")
                        .header("X-Auth-Username", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.username").value("customer"));
        verify(users).getUserByUsername("customer");
        verify(users, never()).getUserByUsername("admin");
    }

    @Test
    void nonAdminCannotReadAnotherUserByUsername() throws Exception {
        actor("alice", "ROLE_CUSTOMER");
        mvc.perform(get("/api/v1/users/username/bob").header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(users);
    }

    @Test
    void uuidLookupChecksOwnershipBeforeReadingPersonalData() throws Exception {
        actor("alice", "ROLE_CUSTOMER");
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/v1/users/" + id).header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(users);
        when(userRepository.existsByIdAndUsername(id, "alice")).thenReturn(true);
        when(users.getUser(id))
                .thenReturn(UserResponse.builder().username("alice").build());
        mvc.perform(get("/api/v1/users/" + id).header("Authorization", "Bearer valid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.username").value("alice"));
    }

    @Test
    void roleNameSubstringNeverGrantsAdmin() throws Exception {
        actor("fake-admin", "ROLE_ADMINISTRATOR");
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(roles);
    }

    @Test
    void roleRevocationTakesEffectOnNextRequestWithTheSameBearer() throws Exception {
        actor("admin", "ROLE_ADMIN");
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer unchanged"))
                .andExpect(status().isOk());
        actor("admin", "ROLE_CUSTOMER");
        mvc.perform(get("/api/v1/roles").header("Authorization", "Bearer unchanged"))
                .andExpect(status().isForbidden());
        verify(roles, times(1)).getAll();
    }

    @Test
    void invalidOrRevokedSessionNeverReachesAController() throws Exception {
        when(authentication.introspect(any()))
                .thenReturn(com.ccadro.identity.dto.response.IntrospectResponse.builder()
                        .valid(false)
                        .build());
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer revoked"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(users);
    }

    @Test
    void reviewerCanReadBranchesButCannotMutateThem() throws Exception {
        actor("reviewer", "ROLE_REVIEWER");
        mvc.perform(get("/api/v1/branches").header("Authorization", "Bearer valid"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/branches/" + UUID.randomUUID()).header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
        verify(branches).getBranches(null, null, false);
        verifyNoMoreInteractions(branches);
    }

    @Test
    void adminMutationAuditUsesTheVerifiedActor() throws Exception {
        actor("admin", "ROLE_ADMIN");
        UUID id = UUID.randomUUID();
        mvc.perform(delete("/api/v1/branches/" + id)
                        .header("Authorization", "Bearer valid")
                        .header("X-Auth-Username", "forged"))
                .andExpect(status().isOk());
        verify(branches).softDeleteBranch(id, "admin");
    }

    @Test
    void customerCannotReadGlobalDashboardOrInternalPagedLists() throws Exception {
        actor("customer", "ROLE_CUSTOMER");
        for (String path : new String[] {
            "/api/v1/operations/dashboard",
            "/api/v1/users/page",
            "/api/v1/staff/page",
            "/api/v1/companies/page",
            "/api/v1/companies/onboarding/page",
            "/api/v1/auth/hub-accounts/page"
        }) mvc.perform(get(path).header("Authorization", "Bearer valid")).andExpect(status().isForbidden());
        verifyNoInteractions(dashboard, users, hubAccounts);
    }

    @Test
    void operatorCannotMutateCatalogOrAdminUsers() throws Exception {
        actor("operator", "ROLE_OPERATOR");
        for (String path : new String[] {
            "/api/v1/roles/DRIVER", "/api/v1/users/" + UUID.randomUUID(), "/api/v1/branches/" + UUID.randomUUID()
        }) mvc.perform(delete(path).header("Authorization", "Bearer valid")).andExpect(status().isForbidden());
        verifyNoInteractions(roles, users, branches);
    }

    @Test
    void publicIntrospectionAcceptsAnExpiredAuthorizationHeader() throws Exception {
        mvc.perform(post("/api/v1/auth/introspect")
                        .header("Authorization", "Bearer stale")
                        .contentType("application/json")
                        .content("{\"token\":\"to-inspect\"}"))
                .andExpect(status().isOk());
        verify(authentication).introspect(argThat(r -> "to-inspect".equals(r.getToken())));
    }

    @Test
    void refreshSecretInJsonCannotAuthenticateWithoutCookie() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType("application/json")
                        .content("{\"refreshToken\":\"body-secret\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(authentication);
    }

    @Test
    void invalidHubStatusNeverFallsBackToUnlockingAnAccount() throws Exception {
        actor("operator", "ROLE_OPERATOR");
        mvc.perform(patch("/api/v1/auth/hub-accounts/driver/status")
                        .header("Authorization", "Bearer valid")
                        .contentType("application/json")
                        .content("{\"status\":\"TYPO\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/auth/hub-accounts/driver/status")
                        .header("Authorization", "Bearer valid")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(hubAccounts);
    }

    @Test
    void malformedJsonIsReportedAsClientError() throws Exception {
        mvc.perform(post("/api/v1/auth/introspect")
                        .contentType("application/json")
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
        verifyNoInteractions(authentication);
    }

    @Test
    void companySelfServicePreservesSeparateReadAndSubmitPermissions() throws Exception {
        String payload =
                """
                {"companyName":"Synthetic company","taxCode":"1234567890","businessLicenseNumber":"TEST",
                 "companyEmail":"contact@example.test","companyPhone":"0900000000","address":"Synthetic address",
                 "representativeName":"Synthetic representative","representativeTitle":"Director",
                 "registrationPdfBase64":"JVBERi0x","authorityPdfBase64":"JVBERi0x"}
                """;
        for (String role : new String[] {
            "ROLE_CUSTOMER",
            "ROLE_ADMIN",
            "ROLE_OPERATOR",
            "ROLE_DISPATCHER",
            "ROLE_SAFETY_MANAGER",
            "ROLE_REVIEWER",
            "ROLE_DRIVER"
        }) {
            actor("actor", role);
            int read = java.util.Set.of("ROLE_REVIEWER", "ROLE_DRIVER").contains(role) ? 403 : 200;
            int submit = java.util.Set.of("ROLE_CUSTOMER", "ROLE_ADMIN").contains(role) ? 200 : 403;
            mvc.perform(get("/api/v1/companies/onboarding/me").header("Authorization", "Bearer valid"))
                    .andExpect(status().is(read));
            mvc.perform(post("/api/v1/companies/onboarding/me")
                            .header("Authorization", "Bearer valid")
                            .contentType("application/json")
                            .content(payload))
                    .andExpect(status().is(submit));
        }
    }
}
