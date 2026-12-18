package com.ccadro.gateway.configuration;

import java.util.Set;

import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;

import reactor.core.publisher.Mono;

/** Cookie-based refresh/logout require an allowed browser Origin; bearer/body clients are unchanged. */
@Component
public final class RefreshCookieOriginFilter implements WebFilter, Ordered {
    private final GatewayPolicy policy;

    public RefreshCookieOriginFilter(GatewayPolicy policy) {
        this.policy = policy;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 35;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var request = exchange.getRequest();
        if (HttpMethod.POST.equals(request.getMethod())
                && Set.of("/api/v1/auth/refresh", "/api/v1/auth/logout")
                        .contains(request.getURI().getPath())
                && request.getCookies().containsKey("ccadro_refresh_token")
                && (request.getHeaders().getOrigin() == null
                        || !policy.getAllowedOrigins()
                                .contains(request.getHeaders().getOrigin()))) {
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            exchange.getResponse().getHeaders().setCacheControl("no-store");
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }
}
