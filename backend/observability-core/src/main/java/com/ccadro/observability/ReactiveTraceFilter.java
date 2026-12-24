package com.ccadro.observability;

import io.micrometer.tracing.Tracer;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;
import java.util.concurrent.atomic.AtomicReference;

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
          var failure = new AtomicReference<Throwable>();
          var span = tracer.currentSpan();
          if (span != null)
            exchange.getResponse().getHeaders().set("X-Trace-Id", span.context().traceId());
          return chain
              .filter(exchange)
              .doOnError(failure::set)
              .doFinally(
                  signal -> {
                    var route =
                        exchange.getAttribute(
                            "org.springframework.cloud.gateway.support.ServerWebExchangeUtils.gatewayRoute");
                    var status = exchange.getResponse().getStatusCode();
                    int fallback = failure.get() instanceof org.springframework.web.ErrorResponse known
                        ? known.getStatusCode().value() : failure.get() != null ? 500 : 200;
                    int code = status == null ? fallback : status.value();
                    LoggerFactory.getLogger("http.access")
                        .atInfo()
                        .addKeyValue("event.action", "http.request")
                        .addKeyValue("event.duration", System.nanoTime() - start)
                        .addKeyValue("http.request.method", exchange.getRequest().getMethod().name())
                        .addKeyValue("http.route", route == null ? "UNMATCHED" : "gateway")
                        .addKeyValue("http.response.status_code", code)
                        .log(
                            "event=http.request method={} route={} status={} duration_ms={}",
                            exchange.getRequest().getMethod(),
                            route == null ? "UNMATCHED" : "gateway",
                            code,
                            (System.nanoTime() - start) / 1000000.0);
                  });
        });
  }
}
