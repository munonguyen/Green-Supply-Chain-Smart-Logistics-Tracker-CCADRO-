package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.ccadro.identity.dto.response.AuthenticationResponse;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.service.AuthenticationService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

class RefreshCookieSecurityTest {
 @Test void productionRefreshCookieCannotBeDowngradedByHttpTransport() {
  var auth=mock(AuthenticationService.class);var controller=new AuthController(auth,mock(UserRepository.class));
  ReflectionTestUtils.setField(controller,"requireSecureCookies",true);
  when(auth.authenticate(isNull(),anyString(),anyString())).thenReturn(AuthenticationResponse.builder().refreshToken("synthetic-refresh").build());
  var request=new MockHttpServletRequest();request.setRemoteAddr("127.0.0.1");request.addHeader("X-Auth-Transport","http");var response=new MockHttpServletResponse();
  controller.authenticate(null,null,null,"fixture",request,response);
  String cookie=response.getHeader("Set-Cookie");assertNotNull(cookie);assertTrue(cookie.contains("Secure"));assertTrue(cookie.contains("HttpOnly"));assertTrue(cookie.contains("SameSite=Lax"));
 }
}
