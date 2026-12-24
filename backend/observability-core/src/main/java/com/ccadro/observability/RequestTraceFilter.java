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
    int failedStatus = 0;
    try {
      chain.doFilter(request, response);
    } catch (IOException | ServletException | RuntimeException error) {
      failedStatus = error instanceof org.springframework.web.ErrorResponse known
          ? known.getStatusCode().value() : 500;
      throw error;
    } finally {
      Object route =
          request.getAttribute(
              "org.springframework.web.servlet.HandlerMapping.bestMatchingPattern");
      LoggerFactory.getLogger("http.access")
          .atInfo()
          .addKeyValue("event.action", "http.request")
          .addKeyValue("event.duration", System.nanoTime() - start)
          .addKeyValue("http.request.method", request.getMethod())
          .addKeyValue("http.route", route == null ? "UNMATCHED" : route.toString())
          .addKeyValue("http.response.status_code", failedStatus != 0 ? failedStatus : response.getStatus())
          .log(
              "event=http.request method={} route={} status={} duration_ms={}",
              request.getMethod(),
              route == null ? "UNMATCHED" : route,
              failedStatus != 0 ? failedStatus : response.getStatus(),
              (System.nanoTime() - start) / 1000000.0);
    }
  }
}
