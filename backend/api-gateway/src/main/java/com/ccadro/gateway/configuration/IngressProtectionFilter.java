package com.ccadro.gateway.configuration;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;

import io.micrometer.core.instrument.MeterRegistry;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Pre-auth controls execute before route/global filters and never aggregate request bodies. */
@Component
public final class IngressProtectionFilter implements WebFilter, Ordered {
    public static final String PEER = IngressProtectionFilter.class.getName() + ".peer";
    private final GatewayPolicy policy;
    private final QuotaService quotas;
    private final MeterRegistry metrics;
    private final List<String> trustedProxies;

    public IngressProtectionFilter(
            GatewayPolicy policy,
            QuotaService quotas,
            MeterRegistry metrics,
            @Value("${gateway.security.trusted-proxy-addresses:}") List<String> trustedProxies) {
        this.policy = policy;
        this.quotas = quotas;
        this.metrics = metrics;
        this.trustedProxies = trustedProxies;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 40;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        String peer = clientAddress(exchange);
        exchange.getAttributes().put(PEER, peer);
        var remote = exchange.getRequest().getRemoteAddress();
        String socketPeer = remote != null && remote.getAddress() != null
                ? remote.getAddress().getHostAddress()
                : "";
        String scheme = exchange.getRequest().getURI().getScheme();
        if (trustedProxies.contains(socketPeer)
                && "https".equals(exchange.getRequest().getHeaders().getFirst("X-Verified-Proto"))) scheme = "https";
        exchange.getAttributes().put("gateway.verifiedScheme", scheme == null ? "http" : scheme);
        var request = exchange.getRequest()
                .mutate()
                .headers(h -> {
                    h.remove("Forwarded");
                    h.remove("X-Forwarded-For");
                    h.remove("X-Forwarded-Host");
                    h.remove("X-Forwarded-Proto");
                    h.remove("X-Real-IP");
                    h.remove("X-Verified-Client-IP");
                    h.remove("X-Verified-Proto");
                })
                .build();
        if (request.getURI().toASCIIString().length() > policy.getMaxUriBytes())
            return reject(exchange, HttpStatus.URI_TOO_LONG);
        long cap = path.startsWith("/api/v1/payments/webhook/")
                ? policy.getWebhookBodyBytes()
                : path.contains("/attachments") || path.contains("/uploads")
                        ? policy.getUploadBodyBytes()
                        : policy.getMaxBodyBytes();
        if (request.getHeaders().getContentLength() > cap) return reject(exchange, HttpStatus.PAYLOAD_TOO_LARGE);
        var counted = new ServerHttpRequestDecorator(request) {
            @Override
            public Flux<DataBuffer> getBody() {
                return Flux.defer(() -> {
                    AtomicLong bytes = new AtomicLong();
                    return super.getBody().handle((buffer, sink) -> {
                        if (bytes.addAndGet(buffer.readableByteCount()) > cap) {
                            DataBufferUtils.release(buffer);
                            metrics.counter("gateway.rejections", "reason", "413")
                                    .increment();
                            sink.error(new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE));
                        } else sink.next(buffer);
                    });
                });
            }
        };
        var sanitized = exchange.mutate().request(counted).build();
        if (HttpMethod.OPTIONS.equals(request.getMethod())
                || path.equals("/livez")
                || path.equals("/readyz")
                || path.startsWith("/actuator/")) return chain.filter(sanitized);
        var rule = policy.ingressRule(path, request.getMethod().name());
        Mono<QuotaService.Decision> allowance = quotas.consume(rule.group(), peer, rule.requests(), rule.burst());
        if (rule.group().equals("device-peer")) {
            String device = path.substring("/api/v1/assets/device-ingest/".length());
            if (device.length() <= 100 && device.matches("[a-zA-Z0-9_.:-]+"))
                allowance = allowance.flatMap(decision -> decision.allowed()
                        ? quotas.consume("device", device, policy.getDeviceRequests(), policy.getDeviceBurst())
                        : Mono.just(decision));
        }
        return allowance
                .onErrorResume(error -> Mono.error(
                        new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Quota store unavailable")))
                .flatMap(decision -> {
                    metrics.counter(
                                    "gateway.quota.decisions",
                                    "group",
                                    rule.group(),
                                    "outcome",
                                    decision.allowed() ? "allowed" : "denied")
                            .increment();
                    if (!decision.allowed())
                        metrics.counter("gateway.rejections", "reason", "429").increment();
                    RateLimitResponse.headers(exchange, decision, rule, policy);
                    return decision.allowed() ? chain.filter(sanitized) : RateLimitResponse.reject(exchange, decision);
                });
    }

    private String clientAddress(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        String peer = remote != null && remote.getAddress() != null
                ? remote.getAddress().getHostAddress()
                : "unknown-peer";
        String verified = exchange.getRequest().getHeaders().getFirst("X-Verified-Client-IP");
        if (trustedProxies.contains(peer)
                && verified != null
                && exchange.getRequest()
                                .getHeaders()
                                .getOrEmpty("X-Verified-Client-IP")
                                .size()
                        == 1
                && (io.netty.util.NetUtil.isValidIpV4Address(verified)
                        || io.netty.util.NetUtil.isValidIpV6Address(verified))) return verified;
        return peer;
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        metrics.counter("gateway.rejections", "reason", Integer.toString(status.value()))
                .increment();
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setCacheControl("no-store");
        if (status == HttpStatus.TOO_MANY_REQUESTS)
            exchange.getResponse()
                    .getHeaders()
                    .set("Retry-After", Long.toString(policy.getQuotaWindow().toSeconds()));
        return exchange.getResponse().setComplete();
    }
}
