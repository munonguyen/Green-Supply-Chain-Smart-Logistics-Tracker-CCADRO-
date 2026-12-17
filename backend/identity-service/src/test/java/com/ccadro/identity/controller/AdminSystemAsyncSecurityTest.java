package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.support.IdentityWebSecurityTestSupport;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

class AdminSystemAsyncSecurityTest extends IdentityWebSecurityTestSupport {
    private static final String HEALTH = "/api/v1/admin/system/health";

    @Test
    void administratorKeepsItsVerifiedContextAcrossAsyncDispatchWithoutASession() throws Exception {
        actor("admin", "ROLE_ADMIN");
        when(systemHealth.health())
                .thenReturn(Mono.fromSupplier(() -> Map.<String, Object>of("expectedServiceCount", 12))
                        .subscribeOn(Schedulers.boundedElastic()));
        var result = mvc.perform(get(HEALTH).header("Authorization", "Bearer verified"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.expectedServiceCount").value(12));
        verify(authentication, times(1)).introspect(any());
        verify(systemHealth, times(1)).health();
        assertNull(result.getRequest().getSession(false));
    }

    @Test
    void aCustomerCannotSubscribeToAdminRuntimeHealth() throws Exception {
        actor("customer", "ROLE_CUSTOMER");
        mvc.perform(get(HEALTH).header("Authorization", "Bearer verified")).andExpect(status().isForbidden());
        verifyNoInteractions(systemHealth);
    }

    @Test
    void forgedActorHeadersDoNotAuthorizeAnonymousRuntimeHealth() throws Exception {
        mvc.perform(get(HEALTH).header("X-Auth-Username", "admin").header("X-Auth-Scope", "ROLE_ADMIN"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(systemHealth);
    }
}
