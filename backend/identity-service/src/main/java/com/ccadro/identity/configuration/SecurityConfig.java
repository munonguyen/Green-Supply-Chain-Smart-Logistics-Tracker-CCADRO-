package com.ccadro.identity.configuration;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

import com.ccadro.identity.security.IdentityAuthenticationFilter;
import com.ccadro.identity.security.SecurityErrorHandler;
import com.ccadro.identity.service.AuthenticationService;

@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    RequestAttributeSecurityContextRepository requestSecurityContexts() {
        return new RequestAttributeSecurityContextRepository();
    }

    @Bean
    IdentityAuthenticationFilter identityAuthenticationFilter(
            AuthenticationService authentication,
            SecurityErrorHandler errors,
            RequestAttributeSecurityContextRepository contexts) {
        return new IdentityAuthenticationFilter(authentication, errors, contexts);
    }

    @Bean
    FilterRegistrationBean<IdentityAuthenticationFilter> identityFilterRegistration(
            IdentityAuthenticationFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // Run exactly once, inside Spring Security's chain.
        return registration;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            IdentityAuthenticationFilter filter,
            SecurityErrorHandler errors,
            RequestAttributeSecurityContextRepository contexts)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(context -> context.securityContextRepository(contexts))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(requests -> requests.requestMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST, IdentityAuthenticationFilter.PUBLIC_AUTH.toArray(String[]::new))
                        .permitAll()
                        .requestMatchers("/api/v1/careers", "/api/v1/careers/**", "/api/v1/health")
                        .permitAll()
                        .requestMatchers("/api/v1/**")
                        .authenticated()
                        .anyRequest()
                        .permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
