package com.ccadro.observability;

import io.micrometer.tracing.Tracer;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

public final class ReactiveTraceFilter implements WebFilter, Ordered {
  private final Tracer tracer;

  public ReactiveTraceFilter(Tracer tracer) {
    this.tracer = tracer;
  }

  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE + 10;
  }

  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    return Mono.defer(
        () -> {
          long start = System.nanoTime();
          var span = tracer.currentSpan();
          if (span != null)
            exchange.getResponse().getHeaders().set("X-Trace-Id", span.context().traceId());
          return chain
              .filter(exchange)
              .doFinally(
                  signal -> {
                    var route =
                        exchange.getAttribute(
                            "org.springframework.cloud.gateway.support.ServerWebExchangeUtils.gatewayRoute");
                    LoggerFactory.getLogger("http.access")
                        .info(
                            "event=http.request method={} route={} status={} duration_ms={}",
                            exchange.getRequest().getMethod(),
                            route == null ? "UNMATCHED" : "gateway",
                            exchange.getResponse().getStatusCode(),
                            (System.nanoTime() - start) / 1000000.0);
                  });
        });
  }
}
