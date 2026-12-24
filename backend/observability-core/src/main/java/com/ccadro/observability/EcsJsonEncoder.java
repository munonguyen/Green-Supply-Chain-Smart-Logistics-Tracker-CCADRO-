package com.ccadro.observability;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.encoder.EncoderBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Opt-in file format; the existing console encoder remains compatible with Loki. */
public final class EcsJsonEncoder extends EncoderBase<ILoggingEvent> {
  private final ObjectMapper json = new ObjectMapper();
  private String service = "unknown";

  public void setService(String value) { service = value; }
  public byte[] headerBytes() { return null; }
  public byte[] footerBytes() { return null; }

  public byte[] encode(ILoggingEvent event) {
    var entry = new LinkedHashMap<String, Object>();
    entry.put("@timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString());
    entry.put("ecs", Map.of("version", "8.11.0"));
    entry.put("service", Map.of("name", service));
    entry.put("log", Map.of("level", event.getLevel().toString().toLowerCase(Locale.ROOT),
        "logger", LogSanitizer.text(event.getLoggerName())));
    entry.put("message", LogSanitizer.text(event.getFormattedMessage()));
    var mdc = event.getMDCPropertyMap();
    String trace = mdc.getOrDefault("traceId", ""), span = mdc.getOrDefault("spanId", "");
    if (trace.matches("[0-9a-f]{32}")) entry.put("trace", Map.of("id", trace));
    if (span.matches("[0-9a-f]{16}")) entry.put("span", Map.of("id", span));
    var fields = new HashMap<String, Object>();
    if (event.getKeyValuePairs() != null)
      for (var pair : event.getKeyValuePairs()) fields.put(pair.key, pair.value);
    var details = new LinkedHashMap<String, Object>();
    copyTag(fields, details, "event.action", "action");
    copyTag(fields, details, "event.outcome", "outcome");
    if (fields.get("event.duration") instanceof Number n && n.longValue() >= 0)
      details.put("duration", n.longValue());
    if (!details.isEmpty()) entry.put("event", details);
    if (fields.get("http.request.method") instanceof String method && method.matches("[A-Z]{3,12}")) {
      var http = new LinkedHashMap<String, Object>();
      http.put("request", Map.of("method", method));
      if (fields.get("http.response.status_code") instanceof Number n && n.intValue() >= 100 && n.intValue() <= 599)
        http.put("response", Map.of("status_code", n.intValue()));
      if (fields.get("http.route") instanceof String route && route.length() <= 256)
        http.put("route", LogSanitizer.text(route));
      entry.put("http", http);
    }
    if (event.getThrowableProxy() != null) {
      var error = event.getThrowableProxy();
      entry.put("error", Map.of("type", error.getClassName(), "stack_trace",
          String.join("\n", Arrays.stream(error.getStackTraceElementProxyArray()).limit(32)
              .map(Object::toString).map(LogSanitizer::text).toList())));
    }
    try { return (json.writeValueAsString(entry) + "\n").getBytes(StandardCharsets.UTF_8); }
    catch (Exception failure) {
      addError("ECS log encoding failed", failure);
      return new byte[0];
    }
  }

  private static void copyTag(Map<String, Object> fields, Map<String, Object> target, String key, String name) {
    if (fields.get(key) instanceof String text && text.matches("[A-Za-z0-9_.-]{1,80}")) target.put(name, text);
  }
}
