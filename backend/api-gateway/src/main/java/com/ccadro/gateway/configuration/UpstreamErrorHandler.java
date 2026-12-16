package com.ccadro.gateway.configuration;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeoutException;

import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import reactor.core.publisher.Mono;

/** Preserve domain errors; map unavailable breaker/transport to bounded infrastructure failures. */
@Component
public final class UpstreamErrorHandler implements ErrorWebExceptionHandler, Ordered {
    @Override
    public int getOrder() {
        return -2;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) return Mono.error(error);
        HttpStatus status = null;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException || cause instanceof io.netty.handler.timeout.ReadTimeoutException)
                status = HttpStatus.GATEWAY_TIMEOUT;
            else if (cause instanceof CallNotPermittedException
                    || cause instanceof io.github.resilience4j.bulkhead.BulkheadFullException
                    || cause instanceof java.net.ConnectException) status = HttpStatus.SERVICE_UNAVAILABLE;
            else if (cause
                    instanceof
                    org.springframework.cloud.gateway.filter.factory.SpringCloudCircuitBreakerFilterFactory
                            .CircuitBreakerStatusCodeException
                    upstream)
                status = HttpStatus.resolve(upstream.getStatusCode().value());
        }
        if (status == null) return Mono.error(error);
        exchange.getResponse().setStatusCode(status);
        if (status == HttpStatus.SERVICE_UNAVAILABLE)
            exchange.getResponse().getHeaders().set("Retry-After", "1");
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        exchange.getResponse().getHeaders().setCacheControl("no-store");
        return exchange.getResponse()
                .writeWith(Mono.just(exchange.getResponse()
                        .bufferFactory()
                        .wrap(("{\"code\":" + status.value() + ",\"message\":\"Upstream unavailable\"}")
                                .getBytes(StandardCharsets.UTF_8))));
    }
}
