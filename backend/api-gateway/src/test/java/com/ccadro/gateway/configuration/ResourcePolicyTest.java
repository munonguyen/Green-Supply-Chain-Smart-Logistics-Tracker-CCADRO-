package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.InetSocketAddress;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.*;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ResourcePolicyTest {
    @Test
    void onlyConfiguredProxyCanAttestHttpsTransport() {
        var quotas = mock(QuotaService.class);
        when(quotas.consume(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.just(new QuotaService.Decision(true, 0, 1)));
        var filter = new IngressProtectionFilter(
                new GatewayPolicy(), quotas, new SimpleMeterRegistry(), List.of("192.0.2.10"));
        for (String peer : List.of("192.0.2.10", "192.0.2.20")) {
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("http://localhost/api/v1/auth/token")
                    .remoteAddress(new InetSocketAddress(peer, 1234))
                    .header("X-Verified-Proto", "https")
                    .build());
            StepVerifier.create(filter.filter(exchange, sanitized -> {
                        assertFalse(sanitized.getRequest().getHeaders().containsHeader("X-Verified-Proto"));
                        assertEquals(
                                peer.equals("192.0.2.10") ? "https" : "http",
                                sanitized.getAttribute("gateway.verifiedScheme"));
                        return Mono.empty();
                    }))
                    .verifyComplete();
        }
    }

    @Test
    void breakerStatusExceptionPreservesUnavailableInsteadOfReturning500() {
        var error = mock(
                org.springframework.cloud.gateway.filter.factory.SpringCloudCircuitBreakerFilterFactory
                        .CircuitBreakerStatusCodeException.class);
        when(error.getStatusCode()).thenReturn(HttpStatus.SERVICE_UNAVAILABLE);
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/routing/calculate/test"));
        StepVerifier.create(new UpstreamErrorHandler().handle(exchange, error)).verifyComplete();
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
    }

    @Test
    void wildcardOriginsAndInvalidLimitsAreRejectedAtStartup() {
        var policy = new GatewayPolicy();
        policy.setAllowedOrigins(List.of("https://*.example.org"));
        assertThrows(IllegalArgumentException.class, policy::afterPropertiesSet);
        policy.setAllowedOrigins(List.of("https://example.org"));
        policy.afterPropertiesSet();
        policy.setAuthRequests(0);
        assertThrows(IllegalArgumentException.class, policy::afterPropertiesSet);
    }

    @Test
    void actualChunkedBodyBytesAreBoundedWithoutAggregating() {
        var policy = new GatewayPolicy();
        policy.setMaxBodyBytes(5);
        policy.setRateLimitEnabled(false);
        var quotas = mock(QuotaService.class);
        when(quotas.consume(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.just(new QuotaService.Decision(true, 0, 1)));
        var filter = new IngressProtectionFilter(policy, quotas, new SimpleMeterRegistry(), List.of());
        var buffers = DefaultDataBufferFactory.sharedInstance;
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/shipments")
                .body(Flux.just(buffers.wrap(new byte[3]), buffers.wrap(new byte[3]))));
        StepVerifier.create(
                        filter.filter(exchange, e -> e.getRequest().getBody().then()))
                .expectErrorMatches(e -> e instanceof org.springframework.web.server.ResponseStatusException r
                        && r.getStatusCode().value() == 413)
                .verify();
    }

    @Test
    void anonymousQuotaIsBeforeAuthenticationAndForwardedSpoofingCannotChooseKey() {
        var policy = new GatewayPolicy();
        var quotas = mock(QuotaService.class);
        when(quotas.consume(eq("auth-peer"), eq("192.0.2.1"), eq(30), eq(15)))
                .thenReturn(Mono.just(new QuotaService.Decision(false, 12, 0)));
        var filter = new IngressProtectionFilter(policy, quotas, new SimpleMeterRegistry(), List.of());
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/token")
                .remoteAddress(new InetSocketAddress("192.0.2.1", 1234))
                .header("X-Verified-Client-IP", "203.0.113.5")
                .header("X-Forwarded-For", "203.0.113.6")
                .build());
        StepVerifier.create(filter.filter(exchange, e -> {
                    fail("must not reach auth");
                    return Mono.empty();
                }))
                .verifyComplete();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertEquals("12", exchange.getResponse().getHeaders().getFirst("Retry-After"));
    }

    @Test
    void allowedCorsAndBlockedPathsKeepSecurityHeaders() {
        var http = org.springframework.test.web.reactive.server.WebTestClient.bindToWebHandler(
                        e -> e.getResponse().setComplete())
                .webFilter(
                        new SecurityHeadersFilter(),
                        new PublicSurfaceFilter(),
                        new WebClientConfiguration().corsWebFilter(new GatewayPolicy()))
                .configureClient()
                .baseUrl("http://localhost")
                .build();
        http.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus()
                .isNotFound()
                .expectHeader()
                .valueEquals("X-Frame-Options", "DENY");
        http.options()
                .uri("/api/v1/shipments")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Authorization,Content-Type")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals("Access-Control-Allow-Origin", "http://localhost:5173");
        http.options()
                .uri("/api/v1/shipments")
                .header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST")
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectHeader()
                .valueEquals("X-Content-Type-Options", "nosniff");
    }

    @Test
    void refreshAndWebhookDoNotConsumeLoginQuota() {
        var policy = new GatewayPolicy();
        var quotas = mock(QuotaService.class);
        when(quotas.consume(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.just(new QuotaService.Decision(true, 0, 1)));
        var filter = new IngressProtectionFilter(policy, quotas, new SimpleMeterRegistry(), List.of());
        for (String path : List.of("/api/v1/auth/refresh", "/api/v1/payments/webhook/demo", "/api/v1/auth/register")) {
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.post(path)
                    .remoteAddress(new InetSocketAddress("192.0.2.1", 1234))
                    .build());
            StepVerifier.create(filter.filter(exchange, e -> Mono.empty())).verifyComplete();
        }
        verify(quotas).consume("refresh-peer", "192.0.2.1", 60, 20);
        verify(quotas).consume("webhook-peer", "192.0.2.1", 120, 30);
        verify(quotas).consume("register-peer", "192.0.2.1", 5, 3);
        verify(quotas, never()).consume(eq("auth-peer"), anyString(), anyInt(), anyInt());
    }

    @Test
    void refreshCookieRequiresAllowedOriginButBodyTokenClientsRemainUsable() {
        var http = org.springframework.test.web.reactive.server.WebTestClient.bindToWebHandler(
                        e -> e.getResponse().setComplete())
                .webFilter(new RefreshCookieOriginFilter(new GatewayPolicy()))
                .configureClient()
                .baseUrl("http://localhost")
                .build();
        http.post()
                .uri("/api/v1/auth/refresh")
                .cookie("ccadro_refresh_token", "synthetic")
                .exchange()
                .expectStatus()
                .isForbidden();
        http.post()
                .uri("/api/v1/auth/refresh")
                .cookie("ccadro_refresh_token", "synthetic")
                .header("Origin", "https://evil.example")
                .exchange()
                .expectStatus()
                .isForbidden();
        http.post()
                .uri("/api/v1/auth/refresh")
                .cookie("ccadro_refresh_token", "synthetic")
                .header("Origin", "http://localhost:5173")
                .exchange()
                .expectStatus()
                .isOk();
        http.post().uri("/api/v1/auth/refresh").exchange().expectStatus().isOk();
    }
}
