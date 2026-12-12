package com.verdant.shared;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

public record Actor(Long id, String username, String displayName, Role role) {
  public static Actor from(Authentication auth) {
    Jwt jwt = (Jwt) auth.getPrincipal();
    return new Actor(
        Long.valueOf(jwt.getSubject()),
        jwt.getClaimAsString("username"),
        jwt.getClaimAsString("name"),
        Role.valueOf(jwt.getClaimAsString("role")));
  }
}
