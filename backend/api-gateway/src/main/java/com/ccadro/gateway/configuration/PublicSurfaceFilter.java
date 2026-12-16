package com.ccadro.gateway.configuration;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/** External boundary, including local WebFlux endpoints that bypass Gateway GlobalFilters. */
@Component
public class PublicSurfaceFilter implements WebFilter, Ordered {
    private static final Set<String> PRIVATE_SEGMENTS =
            Set.of("internal", "actuator", "api-docs", "swagger-ui", "swagger-ui.html", "swagger-resources", "webjars");

    @org.springframework.beans.factory.annotation.Value("${management.server.port:${server.port:8888}}")
    private int managementPort;

    @org.springframework.beans.factory.annotation.Value("${server.port:8888}")
    private int servingPort;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        var local = exchange.getRequest().getLocalAddress();
        // A dedicated loopback listener is trusted by socket address, never by Host or forwarded
        // headers.
        boolean privateListener = local != null
                && local.getAddress() != null
                && local.getAddress().isLoopbackAddress()
                && managementPort != servingPort
                && local.getPort() == managementPort;
        if (privateListener && (path.equals("/actuator") || path.startsWith("/actuator/"))) {
            return chain.filter(exchange);
        }
        String rawPath = exchange.getRequest().getURI().getRawPath().toLowerCase(Locale.ROOT);
        boolean ambiguousPath = rawPath.contains("%2f")
                || rawPath.contains("%5c")
                || rawPath.contains("%2e")
                || rawPath.contains("%25")
                || path.contains(";")
                || path.contains("\\")
                || path.contains("//")
                || Arrays.asList(path.split("/")).contains("..");
        boolean privatePath = path.equals("/services")
                || path.startsWith("/services/")
                || Arrays.stream(path.split("/")).anyMatch(PRIVATE_SEGMENTS::contains);
        // These commands are used directly by trusted services, never by public clients.
        boolean internalCommand = path.equals("/api/v1/notifications/dispatch")
                || path.startsWith("/api/v1/notifications/dispatch/")
                || path.equals("/api/v1/notifications/email")
                || path.startsWith("/api/v1/notifications/email/");
        if (ambiguousPath || privatePath || internalCommand) {
            exchange.getResponse().setStatusCode(HttpStatus.NOT_FOUND);
            exchange.getResponse().getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-store");
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
