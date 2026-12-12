package com.verdant.auth;

import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
  @Bean
  PasswordEncoder passwords() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  UserDetailsService users(AccountRepository accounts) {
    return username ->
        accounts
            .findByUsernameIgnoreCase(username)
            .map(
                a ->
                    User.withUsername(a.getUsername())
                        .password(a.getPasswordHash())
                        .roles(a.getRole().name())
                        .disabled(!a.isActive())
                        .build())
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
  }

  @Bean
  @org.springframework.core.annotation.Order(1)
  SecurityFilterChain internal(HttpSecurity http, com.verdant.shared.ServiceJwt jwt)
      throws Exception {
    return http.securityMatcher("/internal/**")
        .csrf(c -> c.disable())
        .sessionManagement(
            s ->
                s.sessionCreationPolicy(
                    org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(r -> r.anyRequest().hasAuthority("SCOPE_internal"))
        .oauth2ResourceServer(
            o -> o.jwt(j -> j.decoder(jwt.decoder()).jwtAuthenticationConverter(jwt.converter())))
        .build();
  }

  @Bean
  @org.springframework.core.annotation.Order(2)
  SecurityFilterChain security(HttpSecurity http) throws Exception {
    // Standard server-side sessions and CSRF; no custom JWT/refresh-token flow.
    return http.authorizeHttpRequests(
            r ->
                r.requestMatchers(
                        "/api/auth/csrf",
                        "/api/auth/login",
                        "/actuator/health",
                        "/",
                        "/index.html",
                        "/assets/**",
                        "/favicon.svg",
                        "/error")
                    .permitAll()
                    .requestMatchers("/api/**")
                    .authenticated()
                    .anyRequest()
                    .denyAll())
        .formLogin(
            f ->
                f.loginProcessingUrl("/api/auth/login")
                    .successHandler((req, res, auth) -> res.setStatus(204))
                    .failureHandler((req, res, error) -> res.sendError(401, "Invalid credentials")))
        .logout(
            l ->
                l.logoutUrl("/api/auth/logout")
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(
                        (req, res, error) -> res.sendError(HttpStatus.UNAUTHORIZED.value()))
                    .accessDeniedHandler(
                        (req, res, error) -> res.sendError(HttpStatus.FORBIDDEN.value())))
        .build();
  }
}
