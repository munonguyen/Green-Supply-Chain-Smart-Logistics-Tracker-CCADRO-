package com.ccadro.identity.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.service.AuthenticationService;
import com.fasterxml.jackson.databind.ObjectMapper;

class IdentityAuthenticationFilterTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private IdentityAuthenticationFilter filter(AuthenticationService service) {
        return new IdentityAuthenticationFilter(
                service,
                new SecurityErrorHandler(new ObjectMapper().findAndRegisterModules()),
                new org.springframework.security.web.context.RequestAttributeSecurityContextRepository());
    }

    @Test
    void verifiedTokenBuildsCredentialFreeContextAndClearsItAfterTheRequest() throws Exception {
        var service = mock(AuthenticationService.class);
        when(service.introspect(any()))
                .thenReturn(IntrospectResponse.builder()
                        .valid(true)
                        .username("customer")
                        .scope("ROLE_CUSTOMER CARBON_READ")
                        .sessionId("sid")
                        .build());
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.addHeader("Authorization", "Bearer token");
        request.addHeader("X-Auth-Username", "admin");
        request.addHeader("X-Auth-Scope", "ROLE_ADMIN");
        var response = new MockHttpServletResponse();
        filter(service).doFilter(request, response, (req, res) -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            assertEquals("customer", authentication.getName());
            assertNull(authentication.getCredentials());
            var actor = (IdentityPrincipal) authentication.getPrincipal();
            assertFalse(actor.isAdmin());
            assertTrue(actor.hasAuthority("CARBON_READ"));
        });
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(request.getSession(false));
        assertTrue(new org.springframework.security.web.context.RequestAttributeSecurityContextRepository()
                .containsContext(request));
    }

    @Test
    void invalidSessionIsRejectedBeforeTheController() throws Exception {
        var service = mock(AuthenticationService.class);
        when(service.introspect(any()))
                .thenReturn(IntrospectResponse.builder().valid(false).build());
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.addHeader("Authorization", "Bearer revoked");
        var response = new MockHttpServletResponse();
        filter(service).doFilter(request, response, (req, res) -> fail());
        assertEquals(401, response.getStatus());
    }

    @Test
    void publicRefreshDoesNotValidateAnExpiredAccessToken() throws Exception {
        var service = mock(AuthenticationService.class);
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        request.addHeader("Authorization", "Bearer expired");
        var chain = new MockFilterChain();
        filter(service).doFilter(request, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
        verifyNoInteractions(service);
    }
}
