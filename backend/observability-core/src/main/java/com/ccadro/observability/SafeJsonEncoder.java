package com.ccadro.observability;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.encoder.EncoderBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Structured correlation without request bodies, query strings, tokens or PDF attachments. */
public final class SafeJsonEncoder extends EncoderBase<ILoggingEvent> {
  private final ObjectMapper json = new ObjectMapper();
  private String service = "unknown";

  public void setService(String value) {
    service = value;
  }

  public byte[] headerBytes() {
    return null;
  }

  public byte[] footerBytes() {
    return null;
  }

  public byte[] encode(ILoggingEvent event) {
    var entry = new LinkedHashMap<String, Object>();
    entry.put("timestamp", java.time.Instant.ofEpochMilli(event.getTimeStamp()).toString());
    entry.put("service", service);
    entry.put("level", event.getLevel().toString());
    entry.put("logger", event.getLoggerName());
    entry.put("thread", event.getThreadName());
    entry.put("traceId", event.getMDCPropertyMap().getOrDefault("traceId", ""));
    entry.put("spanId", event.getMDCPropertyMap().getOrDefault("spanId", ""));
    entry.put("message", redact(event.getFormattedMessage()));
    if (event.getThrowableProxy() != null) {
      entry.put("errorType", event.getThrowableProxy().getClassName());
      var causes = new ArrayList<String>();
      for (var cause = event.getThrowableProxy().getCause();
          cause != null && causes.size() < 8;
          cause = cause.getCause()) causes.add(cause.getClassName());
      entry.put("causeTypes", causes);
      entry.put(
          "stack",
          Arrays.stream(event.getThrowableProxy().getStackTraceElementProxyArray())
              .limit(32)
              .map(Object::toString)
              .toList());
    }
    try {
      return (json.writeValueAsString(entry) + "\n").getBytes(StandardCharsets.UTF_8);
    } catch (Exception error) {
      return "{\"level\":\"ERROR\",\"message\":\"log_encoding_failed\"}\n"
          .getBytes(StandardCharsets.UTF_8);
    }
  }

  public static String redact(String value) {
    return LogSanitizer.text(value);
  }
}
