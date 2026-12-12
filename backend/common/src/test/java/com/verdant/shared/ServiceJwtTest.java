package com.verdant.shared;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class ServiceJwtTest {
  final String secret = "test-only-shared-key-not-for-production-123456";

  @Test
  void userTokenIsBoundToTheIntendedService() {
    String token =
        new ServiceJwt(secret, "identity")
            .user(new Actor(1L, "driver", "Test", Role.DRIVER), "logistics");
    assertEquals(
        "DRIVER",
        new ServiceJwt(secret, "logistics").decoder().decode(token).getClaimAsString("role"));
    assertThrows(
        JwtException.class, () -> new ServiceJwt(secret, "carbon").decoder().decode(token));
  }

  @Test
  void forgedSignatureIsRejected() {
    String token =
        new ServiceJwt("different-test-key-not-for-production-123456", "identity")
            .internal("logistics");
    assertThrows(
        JwtException.class, () -> new ServiceJwt(secret, "logistics").decoder().decode(token));
  }

  @Test
  void internalTokenDoesNotGrantAHumanRole() {
    var security = new ServiceJwt(secret, "logistics");
    var token = security.decoder().decode(new ServiceJwt(secret, "carbon").internal("logistics"));
    var authorities = security.converter().convert(token).getAuthorities();
    assertTrue(authorities.stream().anyMatch(a -> a.getAuthority().equals("SCOPE_internal")));
    assertTrue(authorities.stream().noneMatch(a -> a.getAuthority().startsWith("ROLE_")));
  }
}
