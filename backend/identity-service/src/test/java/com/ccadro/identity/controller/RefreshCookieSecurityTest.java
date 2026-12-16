package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.ccadro.identity.dto.response.AuthenticationResponse;
import com.ccadro.identity.service.AuthenticationService;

class RefreshCookieSecurityTest {
    @Test
    void productionRefreshCookieCannotBeDowngradedByHttpTransport() {
        var auth = mock(AuthenticationService.class);
        var controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(false));
        controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(true));
        when(auth.authenticate(isNull(), anyString(), anyString()))
                .thenReturn(AuthenticationResponse.builder()
                        .refreshToken("synthetic-refresh")
                        .build());
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Auth-Transport", "http");
        var response = new MockHttpServletResponse();
        controller.authenticate(null, null, null, "fixture", request, response);
        String cookie = response.getHeader("Set-Cookie");
        assertNotNull(cookie);
        assertTrue(cookie.contains("Secure"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
    }

    @Test
    void loginAndRotationNeverSerializeRefreshCredentials() throws Exception {
        var auth = mock(AuthenticationService.class);
        var controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(false));
        var issued = AuthenticationResponse.builder()
                .token("public-access")
                .refreshToken("private-refresh")
                .build();
        when(auth.authenticate(isNull(), anyString(), anyString())).thenReturn(issued);
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        var response = new MockHttpServletResponse();
        var result = controller.authenticate(null, null, null, "fixture", request, response);
        var json = new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules()
                .valueToTree(result);
        assertEquals("public-access", json.path("result").path("token").asText());
        assertFalse(json.path("result").has("refreshToken"));
        assertTrue(response.getHeader("Set-Cookie").contains("private-refresh"));
        assertFalse(issued.toString().contains("private-refresh"));
        assertFalse(issued.toString().contains("public-access"));
    }

    @Test
    void refreshBodyCannotAuthenticateWithoutTheCookie() {
        var auth = mock(AuthenticationService.class);
        var controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(false));
        var body = com.ccadro.identity.dto.request.RefreshTokenRequest.builder()
                .refreshToken("body-secret")
                .build();
        assertThrows(
                com.ccadro.identity.exception.AppException.class,
                () -> controller.refresh(
                        body, null, null, "fixture", new MockHttpServletRequest(), new MockHttpServletResponse()));
        verifyNoInteractions(auth);
    }

    @Test
    void rotationUsesCookieAndHidesTheNewSecret() throws Exception {
        var auth = mock(AuthenticationService.class);
        var controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(false));
        when(auth.refreshAccessToken(any(), anyString(), anyString()))
                .thenReturn(AuthenticationResponse.builder()
                        .token("next-access")
                        .refreshToken("next-private-cookie")
                        .build());
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        var response = new MockHttpServletResponse();
        var result = controller.refresh(
                com.ccadro.identity.dto.request.RefreshTokenRequest.builder()
                        .refreshToken("ignored-body")
                        .build(),
                "cookie-current",
                "Bearer previous-access",
                "fixture",
                request,
                response);
        verify(auth)
                .refreshAccessToken(
                        argThat(r -> "cookie-current".equals(r.getRefreshToken())), eq("fixture"), eq("127.0.0.1"));
        assertFalse(new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules()
                .valueToTree(result)
                .path("result")
                .has("refreshToken"));
        assertTrue(response.getHeader("Set-Cookie").contains("next-private-cookie"));
    }

    @Test
    void logoutRevokesCookieRatherThanARefreshSecretSuppliedInJson() throws Exception {
        var auth = mock(AuthenticationService.class);
        var controller = new AuthController(
                auth,
                new com.ccadro.identity.service.BrowserSessionService(auth),
                mock(com.ccadro.identity.service.ChatDirectoryService.class),
                new com.ccadro.identity.security.RefreshTokenCookie(false));
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        var response = new MockHttpServletResponse();
        controller.logout(
                com.ccadro.identity.dto.request.LogoutRequest.builder()
                        .refreshToken("ignored-body")
                        .build(),
                "cookie-session",
                "Bearer access",
                request,
                response);
        verify(auth)
                .logout(argThat(r -> "cookie-session".equals(r.getRefreshToken()) && "access".equals(r.getToken())));
        assertTrue(response.getHeader("Set-Cookie").contains("Max-Age=0"));
    }
}
