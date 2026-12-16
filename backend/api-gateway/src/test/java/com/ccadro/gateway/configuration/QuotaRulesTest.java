package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import reactor.core.publisher.Mono;

class QuotaRulesTest {
    @Test
    void businessWritesAreNotChargedToThePollingBudget() {
        var policy = new GatewayPolicy();
        assertEquals(
                "principal-read",
                policy.principalRule("/api/v1/shipments/page", "GET").group());
        assertEquals(
                "principal-write",
                policy.principalRule("/api/v1/shipments", "POST").group());
        assertEquals(
                "principal-review",
                policy.principalRule("/api/v1/applications/a/stage", "PATCH").group());
        assertEquals(
                "principal-review",
                policy.principalRule("/api/v1/assets/quality-reviews/a/handling", "PATCH")
                        .group());
        assertEquals(
                "principal-telemetry",
                policy.principalRule("/api/v1/tracking/telemetry", "POST").group());
        assertEquals(
                "principal-read",
                policy.principalRule("/api/v1/tracking/trips/a/telemetry", "GET")
                        .group());
        assertEquals(
                "application-peer",
                policy.ingressRule("/api/v1/careers/apply", "POST").group());
        assertEquals(
                "lookup-peer",
                policy.ingressRule("/api/v1/careers/status", "GET").group());
        assertEquals(
                "public-peer",
                policy.ingressRule("/api/v1/careers/openings", "GET").group());
    }

    @Test
    void principalDenialUsesActualWaitAndDoesNotCallUpstream() {
        var quotas = mock(QuotaService.class);
        when(quotas.consume("principal-review", "reviewer", 20, 5))
                .thenReturn(Mono.just(new QuotaService.Decision(false, 3, 0)));
        var filter = new PrincipalQuotaFilter(quotas, new GatewayPolicy(), new SimpleMeterRegistry());
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.patch("/api/v1/applications/a/stage")
                .header("X-Auth-Username", "Reviewer")
                .build());
        filter.filter(exchange, e -> {
                    fail("denied request reached upstream");
                    return Mono.empty();
                })
                .block();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertEquals("3", exchange.getResponse().getHeaders().getFirst("Retry-After"));
        assertEquals("0", exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));
        assertEquals("no-store", exchange.getResponse().getHeaders().getCacheControl());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("429"));
    }

    @Test
    void redisFailureFailsClosedAndInvalidBurstIsRejected() {
        var quotas = mock(QuotaService.class);
        when(quotas.consume(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.error(new IllegalStateException("Redis down")));
        var filter = new IngressProtectionFilter(new GatewayPolicy(), quotas, new SimpleMeterRegistry(), List.of());
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> filter.filter(
                        MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/careers/apply")
                                .build()),
                        e -> {
                            fail("must not reach upstream");
                            return Mono.empty();
                        })
                .block());
        assertEquals(503, error.getStatusCode().value());
        var policy = new GatewayPolicy();
        policy.setAuthBurst(31);
        assertThrows(IllegalArgumentException.class, policy::afterPropertiesSet);
    }
}
