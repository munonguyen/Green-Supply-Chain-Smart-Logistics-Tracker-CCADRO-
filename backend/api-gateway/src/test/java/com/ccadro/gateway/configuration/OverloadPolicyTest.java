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

class OverloadPolicyTest {
    @Test
    void fullBulkheadReturnsRetryable503InsteadOf500() {
        var ex = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/shipments/page").build());
        var full = io.github.resilience4j.bulkhead.BulkheadFullException.createBulkheadFullException(
                io.github.resilience4j.bulkhead.Bulkhead.ofDefaults("test"));
        new UpstreamErrorHandler().handle(ex, new RuntimeException(full)).block();
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getResponse().getStatusCode());
        assertEquals("1", ex.getResponse().getHeaders().getFirst("Retry-After"));
    }

    @Test
    void peerAndAnonymousAndLoginBudgetsRemainSeparate() {
        var policy = new GatewayPolicy();
        var quotas = mock(QuotaService.class);
        when(quotas.consume(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.just(new QuotaService.Decision(true, 0, 1)));
        var filter = new IngressProtectionFilter(policy, quotas, new SimpleMeterRegistry(), List.of());
        filter.filter(
                        MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/shipments/page")
                                .build()),
                        e -> Mono.empty())
                .block();
        verify(quotas).consume(eq("edge-peer"), anyString(), eq(12000), eq(1000));
        filter.filter(
                        MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/careers/openings")
                                .build()),
                        e -> Mono.empty())
                .block();
        verify(quotas).consume(eq("public-peer"), anyString(), eq(120), eq(30));
        filter.filter(
                        MockServerWebExchange.from(
                                MockServerHttpRequest.post("/api/v1/auth/token").build()),
                        e -> Mono.empty())
                .block();
        verify(quotas).consume(eq("auth-peer"), anyString(), eq(policy.getAuthRequests()), eq(policy.getAuthBurst()));
    }
}
