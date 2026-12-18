package com.ccadro.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.ObjectMapper;

class ServiceAuthenticationFilterTest {
    @Test
    void temporarySessionCannotReachAnyBusinessControllerEvenWithAnExtraAdminGrant() throws Exception {
        var manager = mock(AuthenticationManager.class);
        when(manager.authenticate(any()))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        new ServiceActor(
                                "new-employee",
                                "",
                                "",
                                Set.of("PASSWORD_CHANGE_REQUIRED", "ROLE_ADMIN"),
                                null,
                                null,
                                "sid",
                                false),
                        null,
                        java.util.List.of(
                                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                        "PASSWORD_CHANGE_REQUIRED"),
                                new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))));
        var request = new MockHttpServletRequest("GET", "/api/v1/assets/vehicles");
        request.addHeader("Authorization", "Bearer fixture");
        var response = new MockHttpServletResponse();
        filter(manager, "asset-service").doFilter(request, response, (r, s) -> fail("No controller may execute"));
        assertEquals(403, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private ServiceAuthenticationFilter filter(AuthenticationManager manager, String application) {
        return new ServiceAuthenticationFilter(
                manager,
                new ServiceSecurityErrors(new ObjectMapper()),
                new ServicePublicRequests(application),
                "fixture-secret");
    }

    @Test
    void forgedIdentityHeadersWithoutCredentialAreRejected() throws Exception {
        var manager = mock(AuthenticationManager.class);
        var request = new MockHttpServletRequest("GET", "/api/v1/assets/vehicles");
        request.addHeader("X-Auth-Scope", "ROLE_ADMIN");
        request.addHeader("X-Auth-Username", "admin");
        var response = new MockHttpServletResponse();
        filter(manager, "asset-service").doFilter(request, response, (r, s) -> fail());
        assertEquals(401, response.getStatus());
        verifyNoInteractions(manager);
    }

    @Test
    void aVerifiedActorOverridesSpoofedHeadersAndNeverKeepsCredentials() throws Exception {
        var actor = new ServiceActor("driver", "", "", Set.of("ROLE_DRIVER"), "HUB-A", null, "sid", false);
        var manager = mock(AuthenticationManager.class);
        when(manager.authenticate(any()))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(actor, null, java.util.List.of()));
        var request = new MockHttpServletRequest("GET", "/api/v1/assets/drivers/me");
        request.addHeader("Authorization", "Bearer fixture");
        request.addHeader("X-Auth-Username", "admin");
        request.addHeader("X-Auth-Scope", "ROLE_ADMIN");
        filter(manager, "asset-service").doFilter(request, new MockHttpServletResponse(), (r, s) -> {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            assertEquals("driver", auth.getName());
            assertNull(auth.getCredentials());
            assertFalse(((ServiceActor) auth.getPrincipal()).hasRole("ADMIN"));
        });
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void anInternalCredentialGrantsOnlyThePeerAuthority() throws Exception {
        var request = new MockHttpServletRequest("PUT", "/internal/payment-evidence/id");
        request.addHeader("X-Internal-Token", "fixture-secret");
        filter(mock(AuthenticationManager.class), "notification-service")
                .doFilter(request, new MockHttpServletResponse(), (r, s) -> {
                    var actor = (ServiceActor) SecurityContextHolder.getContext()
                            .getAuthentication()
                            .getPrincipal();
                    assertTrue(actor.internal());
                    assertEquals(Set.of("INTERNAL_SERVICE"), actor.authorities());
                    assertFalse(actor.hasRole("ADMIN"));
                });
    }

    @Test
    void invalidInternalCredentialIsRejected() throws Exception {
        var request = new MockHttpServletRequest("PUT", "/internal/payment-evidence/id");
        request.addHeader("X-Internal-Token", "wrong");
        var response = new MockHttpServletResponse();
        filter(mock(AuthenticationManager.class), "notification-service").doFilter(request, response, (r, s) -> fail());
        assertEquals(401, response.getStatus());
    }

    @Test
    void identityOutageIs503RatherThanAnInvalidSession() throws Exception {
        var manager = mock(AuthenticationManager.class);
        when(manager.authenticate(any())).thenThrow(new AuthenticationServiceException("offline"));
        var request = new MockHttpServletRequest("GET", "/api/v1/payments");
        request.addHeader("Authorization", "Bearer fixture");
        var response = new MockHttpServletResponse();
        filter(manager, "payment-service").doFilter(request, response, (r, s) -> fail());
        assertEquals(503, response.getStatus());
        assertEquals("5", response.getHeader("Retry-After"));
    }

    @Test
    void anonymousProviderIngressIsLimitedToItsServiceAndPostMethod() {
        var request = new MockHttpServletRequest("POST", "/api/v1/payments/webhook/payos");
        assertTrue(new ServicePublicRequests("payment-service").matches(request));
        assertFalse(new ServicePublicRequests("asset-service").matches(request));
        request.setMethod("GET");
        assertFalse(new ServicePublicRequests("payment-service").matches(request));
    }

    @Test
    void aQueryTokenIsNotATrustedServiceCredential() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/tracking/stream");
        request.addParameter("token", "fixture");
        var response = new MockHttpServletResponse();
        var manager = mock(AuthenticationManager.class);
        filter(manager, "tracking-service").doFilter(request, response, (r, s) -> fail());
        assertEquals(401, response.getStatus());
        verifyNoInteractions(manager);
    }
}
