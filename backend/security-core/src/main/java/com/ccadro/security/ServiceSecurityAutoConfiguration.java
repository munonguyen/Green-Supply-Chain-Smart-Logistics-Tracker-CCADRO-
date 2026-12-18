package com.ccadro.security;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

@AutoConfiguration(
        beforeName = {
            "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
            "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration"
        })
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@EnableWebSecurity
@EnableMethodSecurity
public class ServiceSecurityAutoConfiguration {
    @Bean
    ServicePublicRequests servicePublicRequests(Environment env) {
        return new ServicePublicRequests(env.getProperty("spring.application.name", ""));
    }

    @Bean
    IdentityIntrospectionClient serviceIdentityClient(Environment env) {
        String url = env.getProperty(
                "services.identity.url",
                env.getProperty(
                        "IDENTITY_SERVICE_URL",
                        env.getProperty(
                                "app.services.identity.url",
                                env.getProperty("ccadro.identity-url", "http://localhost:8080"))));
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(4000);
        return new IdentityIntrospectionClient(
                RestClient.builder().baseUrl(url).requestFactory(factory).build());
    }

    @Bean
    AuthenticationManager serviceAuthenticationManager(IdentityIntrospectionClient client) {
        return new ServiceAuthenticationManager(client);
    }

    @Bean
    ServiceSecurityErrors serviceSecurityErrors(ObjectMapper json) {
        return new ServiceSecurityErrors(json);
    }

    @Bean
    ServiceSecurityAdvice serviceSecurityAdvice() {
        return new ServiceSecurityAdvice();
    }

    @Bean
    InternalRestClientFactory internalRestClients(Environment env) {
        return new InternalRestClientFactory(
                env.getProperty("ccadro.internal-token", env.getProperty("CCADRO_INTERNAL_TOKEN", "")));
    }

    @Bean
    ServiceAuthenticationFilter serviceAuthenticationFilter(
            AuthenticationManager manager,
            ServiceSecurityErrors errors,
            ServicePublicRequests publicRequests,
            Environment env) {
        return new ServiceAuthenticationFilter(
                manager,
                errors,
                publicRequests,
                env.getProperty("ccadro.internal-token", env.getProperty("CCADRO_INTERNAL_TOKEN", "")));
    }

    @Bean
    FilterRegistrationBean<ServiceAuthenticationFilter> disableServiceFilterRegistration(
            ServiceAuthenticationFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    SecurityFilterChain serviceSecurityFilterChain(
            HttpSecurity http,
            ServiceAuthenticationFilter filter,
            ServiceSecurityErrors errors,
            ServicePublicRequests publicRequests)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(r -> r.requestMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()
                        .requestMatchers(publicRequests)
                        .permitAll()
                        .requestMatchers("/api/v1/**", "/internal/**")
                        .authenticated()
                        .anyRequest()
                        .permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
