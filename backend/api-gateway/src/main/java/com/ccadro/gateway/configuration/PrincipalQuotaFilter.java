package com.ccadro.gateway.configuration;

import org.springframework.cloud.gateway.filter.*;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;

import reactor.core.publisher.Mono;

@Component
public final class PrincipalQuotaFilter implements GlobalFilter, Ordered {
    private final QuotaService quotas;
    private final GatewayPolicy policy;
    private final io.micrometer.core.instrument.MeterRegistry metrics;

    public PrincipalQuotaFilter(
            QuotaService quotas, GatewayPolicy policy, io.micrometer.core.instrument.MeterRegistry metrics) {
        this.quotas = quotas;
        this.policy = policy;
        this.metrics = metrics;
    }

    @Override
    public int getOrder() {
        return -90;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String username = exchange.getRequest().getHeaders().getFirst("X-Auth-Username");
        if (username == null || username.isBlank()) return chain.filter(exchange);
        var rule = policy.principalRule(
                exchange.getRequest().getURI().getPath(),
                exchange.getRequest().getMethod().name());
        return quotas.consume(rule.group(), username.toLowerCase(java.util.Locale.ROOT), rule.requests(), rule.burst())
                .onErrorMap(
                        error -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Quota store unavailable"))
                .flatMap(decision -> {
                    metrics.counter(
                                    "gateway.quota.decisions",
                                    "group",
                                    rule.group(),
                                    "outcome",
                                    decision.allowed() ? "allowed" : "denied")
                            .increment();
                    RateLimitResponse.headers(exchange, decision, rule, policy);
                    return decision.allowed() ? chain.filter(exchange) : RateLimitResponse.reject(exchange, decision);
                });
    }
}
