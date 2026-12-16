package com.ccadro.gateway.configuration;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

final class RateLimitResponse {
    private RateLimitResponse() {}

    static void headers(
            ServerWebExchange exchange, QuotaService.Decision decision, GatewayPolicy.Rule rule, GatewayPolicy policy) {
        if (!policy.isRateLimitEnabled()) return;
        var h = exchange.getResponse().getHeaders();
        h.set("X-RateLimit-Limit", Integer.toString(rule.requests()));
        h.set("X-RateLimit-Burst", Integer.toString(rule.burst()));
        h.set("X-RateLimit-Window", Long.toString(policy.getQuotaWindow().toSeconds()));
        h.set("X-RateLimit-Remaining", Integer.toString(decision.remaining()));
    }

    static Mono<Void> reject(ServerWebExchange exchange, QuotaService.Decision decision) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().set("Retry-After", Long.toString(Math.max(1, decision.retryAfterSeconds())));
        response.getHeaders().setCacheControl("no-store");
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body =
                "{\"code\":429,\"message\":\"Bạn gửi yêu cầu quá nhanh. Vui lòng chờ theo Retry-After rồi thử lại.\"}"
                        .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
