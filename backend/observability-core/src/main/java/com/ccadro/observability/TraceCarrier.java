package com.ccadro.observability;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.*;

public final class TraceCarrier {
  private final Tracer tracer;
  private final Propagator propagator;

  public TraceCarrier(Tracer tracer, Propagator propagator) {
    this.tracer = tracer;
    this.propagator = propagator;
  }

  public Map<String, String> capture() {
    var result = new HashMap<String, String>();
    var span = tracer.currentSpan();
    if (span != null) propagator.inject(span.context(), result, Map::put);
    return result;
  }

  public String parent() {
    return capture().get("traceparent");
  }

  public Scope resume(String parent, String operation) {
    var builder =
        parent != null && parent.matches("00-[0-9a-f]{32}-[0-9a-f]{16}-0[01]")
            ? propagator.extract(Map.of("traceparent", parent), (map, key) -> map.get(key))
            : tracer.spanBuilder();
    var span = builder.name(operation).start();
    return new Scope(span, tracer.withSpan(span));
  }

  public record Scope(io.micrometer.tracing.Span span, Tracer.SpanInScope scope)
      implements AutoCloseable {
    public void close() {
      scope.close();
      span.end();
    }
  }
}
