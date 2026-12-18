package com.ccadro.security;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

@SpringJUnitConfig(ServiceMethodSecurityTest.Config.class)
@WebAppConfiguration
@TestPropertySource(properties = {"spring.application.name=payment-service", "CCADRO_INTERNAL_TOKEN=fixture-secret"})
class ServiceMethodSecurityTest {
    @Autowired
    WebApplicationContext context;

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("mockIdentity")
    IdentityIntrospectionClient identity;

    MockMvc mvc;

    @BeforeEach
    void setup() {
        reset(identity);
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
    }

    private void actor(String role) {
        when(identity.introspect(anyString()))
                .thenReturn(new IdentityIntrospectionClient.Claims(
                        true, "alice", "ROLE_" + role, "a@example.test", "QA-A", "HUB-A", null, "sid"));
    }

    @Test
    void methodDenialIs403AndCannotBeBypassedWithHeaders() throws Exception {
        actor("CUSTOMER");
        mvc.perform(get("/api/v1/admin-only")
                        .header("Authorization", "Bearer fixture")
                        .header("X-Auth-Scope", "ROLE_ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void principalComesFromCurrentIdentityRatherThanAnIncomingHeader() throws Exception {
        actor("DRIVER");
        mvc.perform(get("/api/v1/own").header("Authorization", "Bearer fixture").header("X-Auth-Username", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"));
    }

    @Test
    void currentRoleRevocationTakesEffectWithTheSameBearer() throws Exception {
        actor("ADMIN");
        mvc.perform(get("/api/v1/admin-only").header("Authorization", "Bearer same"))
                .andExpect(status().isOk());
        actor("CUSTOMER");
        mvc.perform(get("/api/v1/admin-only").header("Authorization", "Bearer same"))
                .andExpect(status().isForbidden());
    }

    @Test
    void peerCredentialsCannotInvokeAnAdminEndpoint() throws Exception {
        mvc.perform(get("/api/v1/admin-only").header("X-Internal-Token", "fixture-secret"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/work").header("X-Internal-Token", "fixture-secret"))
                .andExpect(status().isOk());
    }

    @Test
    void anAdminSessionDoesNotReplaceTheRequiredInternalCredential() throws Exception {
        actor("ADMIN");
        mvc.perform(get("/internal/work").header("Authorization", "Bearer fixture"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidSessionIs401BeforeControllerInvocation() throws Exception {
        when(identity.introspect(anyString()))
                .thenReturn(new IdentityIntrospectionClient.Claims(false, null, null, null, null, null, null, null));
        mvc.perform(get("/api/v1/own").header("Authorization", "Bearer revoked"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestParameterAnnotationsRejectOversizedValuesBeforeInvocation() throws Exception {
        actor("DRIVER");
        mvc.perform(get("/api/v1/lookup").param("cursor", "abc").header("Authorization", "Bearer fixture"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/lookup").param("cursor", "abcd").header("Authorization", "Bearer fixture"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1004));
    }

    @Configuration
    @EnableWebMvc
    @Import({ServiceSecurityAutoConfiguration.class, Endpoints.class})
    static class Config {
        @Bean
        ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        @Primary
        IdentityIntrospectionClient mockIdentity() {
            return mock(IdentityIntrospectionClient.class);
        }
    }

    @RestController
    @PreAuthorize("hasRole('ADMIN')")
    static class Endpoints {
        @GetMapping("/api/v1/lookup")
        @PreAuthorize("hasRole('DRIVER')")
        public Map<String, Boolean> lookup(
                @RequestParam(required = false) @jakarta.validation.constraints.Size(max = 3) String cursor) {
            return Map.of("ok", true);
        }

        @GetMapping("/api/v1/admin-only")
        public Map<String, Boolean> admin() {
            return Map.of("ok", true);
        }

        @GetMapping("/api/v1/own")
        @PreAuthorize("hasRole('DRIVER')")
        public Map<String, String> own(@AuthenticationPrincipal ServiceActor actor) {
            return Map.of("username", actor.username());
        }

        @GetMapping("/internal/work")
        @PreAuthorize("hasAuthority('INTERNAL_SERVICE')")
        public Map<String, Boolean> internal() {
            return Map.of("ok", true);
        }
    }
}
