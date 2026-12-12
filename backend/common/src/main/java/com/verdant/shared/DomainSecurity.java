package com.verdant.shared;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Domains accept signed bearer tokens, never browser sessions or X-Auth-* identity headers. */
@EnableMethodSecurity
public class DomainSecurity {
  @Bean
  org.springframework.security.oauth2.jwt.JwtDecoder decoder(ServiceJwt jwt) {
    return jwt.decoder();
  }

  @Bean
  SecurityFilterChain domainSecurity(
      HttpSecurity http, ServiceJwt jwt, org.springframework.security.oauth2.jwt.JwtDecoder decoder)
      throws Exception {
    return http.csrf(c -> c.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            r ->
                r.requestMatchers("/actuator/health", "/error")
                    .permitAll()
                    .requestMatchers("/internal/**")
                    .hasAuthority("SCOPE_internal")
                    .requestMatchers("/api/**")
                    .hasAnyRole("OPERATOR", "DRIVER", "CUSTOMER")
                    .anyRequest()
                    .denyAll())
        .oauth2ResourceServer(
            o -> o.jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(jwt.converter())))
        .build();
  }
}
