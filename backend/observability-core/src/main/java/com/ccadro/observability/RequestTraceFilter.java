package com.ccadro.observability;

import io.micrometer.tracing.Tracer;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

public final class RequestTraceFilter extends OncePerRequestFilter {
  private final Tracer tracer;

  public RequestTraceFilter(Tracer tracer) {
    this.tracer = tracer;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var span = tracer.currentSpan();
    if (span != null) response.setHeader("X-Trace-Id", span.context().traceId());
    long start = System.nanoTime();
    try {
      chain.doFilter(request, response);
    } finally {
      Object route =
          request.getAttribute(
              "org.springframework.web.servlet.HandlerMapping.bestMatchingPattern");
      LoggerFactory.getLogger("http.access")
          .info(
              "event=http.request method={} route={} status={} duration_ms={}",
              request.getMethod(),
              route == null ? "UNMATCHED" : route,
              response.getStatus(),
              (System.nanoTime() - start) / 1000000.0);
    }
  }
}
