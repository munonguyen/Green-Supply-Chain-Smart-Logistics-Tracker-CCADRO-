package com.ccadro.identity.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.service.AuthenticationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class IdentityAuthenticationFilterTest {
  @Test
  void customerCanSubmitOwnCompanyApplicationWithVerifiedIdentity() throws Exception {
    var authentication = mock(AuthenticationService.class);
    when(authentication.introspect(any()))
        .thenReturn(
            IntrospectResponse.builder()
                .valid(true)
                .username("customer")
                .scope("ROLE_CUSTOMER")
                .build());
    var filter =
        new IdentityAuthenticationFilter(
            authentication, new ObjectMapper().findAndRegisterModules());
    var request = new MockHttpServletRequest("POST", "/api/v1/companies/onboarding/me");
    request.addHeader("Authorization", "Bearer test-session");
    request.addHeader("X-Auth-Username", "other-user");
    var response = new MockHttpServletResponse();
    var reached = new AtomicBoolean();
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          assertEquals(
              "customer",
              ((jakarta.servlet.http.HttpServletRequest) req).getHeader("X-Auth-Username"));
          reached.set(true);
        });
    assertTrue(reached.get());
  }

  @Test
  void customerStillCannotAccessCompanyDirectoryOrReviewAnotherApplication() throws Exception {
    var authentication = mock(AuthenticationService.class);
    when(authentication.introspect(any()))
        .thenReturn(
            IntrospectResponse.builder()
                .valid(true)
                .username("customer")
                .scope("ROLE_CUSTOMER")
                .build());
    var filter =
        new IdentityAuthenticationFilter(
            authentication, new ObjectMapper().findAndRegisterModules());
    for (String path :
        new String[] {
          "/api/v1/companies",
          "/api/v1/companies/onboarding",
          "/api/v1/companies/onboarding/123/review"
        }) {
      var request = new MockHttpServletRequest("GET", path);
      request.addHeader("Authorization", "Bearer test-session");
      var response = new MockHttpServletResponse();
      filter.doFilter(request, response, (req, res) -> fail("Customer must remain isolated"));
      assertEquals(403, response.getStatus());
    }
  }
}
