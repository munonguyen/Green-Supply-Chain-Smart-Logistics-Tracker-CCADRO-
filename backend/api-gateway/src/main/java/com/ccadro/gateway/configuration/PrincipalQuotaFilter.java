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
  public PrincipalQuotaFilter(QuotaService quotas, GatewayPolicy policy) { this.quotas = quotas; this.policy = policy; }
  @Override public int getOrder() { return -90; }
  @Override public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    String username = exchange.getRequest().getHeaders().getFirst("X-Auth-Username");
    if (username == null || username.isBlank()) return chain.filter(exchange);
    boolean telemetry = exchange.getRequest().getURI().getPath().equals("/api/v1/tracking/telemetry");
    return quotas.allow(telemetry ? "principal-telemetry" : "principal", username.toLowerCase(java.util.Locale.ROOT),
        telemetry ? policy.getDeviceRequests() : policy.getUserRequests())
        .onErrorMap(error -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Quota store unavailable"))
        .flatMap(allowed -> {
          if (allowed) return chain.filter(exchange);
          exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
          exchange.getResponse().getHeaders().set("Retry-After", Long.toString(policy.getQuotaWindow().toSeconds()));
          return exchange.getResponse().setComplete();
        });
  }
}
