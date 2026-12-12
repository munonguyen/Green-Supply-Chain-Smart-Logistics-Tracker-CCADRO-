package com.verdant.shared;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

/** Internal tokens only. Browsers authenticate to the gateway using HttpOnly sessions. */
@Component
public class ServiceJwt {
  private static final String ISSUER = "verdant-internal";
  private final JwtEncoder encoder;
  private final String serviceName;
  private final SecretKeySpec key;

  public ServiceJwt(
      @Value("${app.internal-jwt-secret}") String secret,
      @Value("${app.service-name}") String serviceName) {
    if (secret.getBytes(StandardCharsets.UTF_8).length < 32)
      throw new IllegalStateException("INTERNAL_JWT_SECRET must contain at least 32 UTF-8 bytes");
    this.serviceName = serviceName;
    key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
  }

  public String user(Actor actor, String target) {
    return encode(
        target,
        actor.id().toString(),
        Map.of(
            "username",
            actor.username(),
            "name",
            actor.displayName(),
            "role",
            actor.role().name()));
  }

  public String internal(String target) {
    return encode(target, "service:" + serviceName, Map.of("scope", "internal"));
  }

  private String encode(String target, String subject, Map<String, String> extra) {
    Instant now = Instant.now();
    var claims =
        JwtClaimsSet.builder()
            .issuer(ISSUER)
            .subject(subject)
            .audience(List.of(target))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(30));
    extra.forEach(claims::claim);
    return encoder
        .encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
        .getTokenValue();
  }

  public JwtDecoder decoder() {
    var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    OAuth2TokenValidator<Jwt> audience =
        jwt ->
            jwt.getAudience().contains(serviceName)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Wrong service audience", null));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(ISSUER), audience));
    return decoder;
  }

  public JwtAuthenticationConverter converter() {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(
        jwt -> {
          var roles = new ArrayList<org.springframework.security.core.GrantedAuthority>();
          String role = jwt.getClaimAsString("role");
          if (role != null && Arrays.stream(Role.values()).anyMatch(r -> r.name().equals(role)))
            roles.add(new SimpleGrantedAuthority("ROLE_" + role));
          if ("internal".equals(jwt.getClaimAsString("scope")))
            roles.add(new SimpleGrantedAuthority("SCOPE_internal"));
          return roles;
        });
    return converter;
  }
}
