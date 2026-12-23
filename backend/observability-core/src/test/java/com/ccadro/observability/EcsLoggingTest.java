package com.ccadro.observability;

import static org.junit.jupiter.api.Assertions.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;

class EcsLoggingTest {
  private LoggingEvent event(String message) {
    var event = new LoggingEvent();
    event.setLevel(Level.INFO);
    event.setLoggerName("http.access");
    event.setTimeStamp(1);
    event.setMessage(message);
    return event;
  }

  @Test
  void retainsTypedAccessFieldsAndCorrelationWithoutArbitraryMdcOrBody() throws Exception {
    var event = event("Request completed");
    event.addKeyValuePair(new KeyValuePair("event.action", "http.request"));
    event.addKeyValuePair(new KeyValuePair("event.duration", 2500000L));
    event.addKeyValuePair(new KeyValuePair("http.request.method", "POST"));
    event.addKeyValuePair(new KeyValuePair("http.response.status_code", 409));
    event.addKeyValuePair(new KeyValuePair("http.route", "/payments/{code}"));
    event.addKeyValuePair(new KeyValuePair("requestBody", "DO_NOT_COLLECT"));
    event.setMDCPropertyMap(Map.of("traceId", "a".repeat(32), "password", "DO_NOT_COLLECT"));
    var encoder = new EcsJsonEncoder();
    encoder.setService("payment-service");
    String line = new String(encoder.encode(event), java.nio.charset.StandardCharsets.UTF_8);
    var value = new ObjectMapper().readTree(line);
    assertEquals("payment-service", value.at("/service/name").asText());
    assertEquals("a".repeat(32), value.at("/trace/id").asText());
    assertEquals(2500000L, value.at("/event/duration").asLong());
    assertEquals(409, value.at("/http/response/status_code").asInt());
    assertEquals("/payments/{code}", value.at("/http/route").asText());
    assertFalse(line.contains("DO_NOT_COLLECT"));
    assertEquals(1, line.lines().count());
  }

  @Test
  void redactsQuotedCredentialsAndIdentitiesAndSuppressesDocuments() {
    for (String key : new String[]{"password", "refresh_token", "access_token", "api-key", "token", "client_secret", "Cookie", "set-cookie", "sessionId", "national_id", "phone", "license_number"}) {
      String clean = SafeJsonEncoder.redact("{\"" + key + "\": \"sensitive value with spaces\"}");
      assertFalse(clean.contains("sensitive"), key);
    }
    assertEquals("event=log.payload.suppressed reason=sensitive_document_payload",
        SafeJsonEncoder.redact("requestBody={private document}"));
    assertTrue(SafeJsonEncoder.redact("x".repeat(100000)).length() < 8300);
  }

  @Test
  void exceptionMessageAndInvalidTraceNeverReachTheFile() throws Exception {
    var event = event("operation failed");
    event.setThrowableProxy(new ThrowableProxy(new IllegalArgumentException("PRIVATE_EXCEPTION_MESSAGE")));
    event.setMDCPropertyMap(Map.of("traceId", "PRIVATE_TRACE_VALUE"));
    String line = new String(new EcsJsonEncoder().encode(event), java.nio.charset.StandardCharsets.UTF_8);
    var value = new ObjectMapper().readTree(line);
    assertEquals("java.lang.IllegalArgumentException", value.at("/error/type").asText());
    assertFalse(line.contains("PRIVATE_EXCEPTION_MESSAGE"));
    assertFalse(line.contains("PRIVATE_TRACE_VALUE"));
  }

  @Test
  void exportsAnEncoderFixtureForTheRealIngestionContract() throws Exception {
    var event = event("synthetic password=PRIVATE_FIXTURE_SECRET email=PRIVATE_FIXTURE@example.invalid");
    event.setMDCPropertyMap(Map.of("traceId", "a".repeat(32)));
    event.addKeyValuePair(new KeyValuePair("event.action", "http.request"));
    event.addKeyValuePair(new KeyValuePair("event.duration", 2500000L));
    event.addKeyValuePair(new KeyValuePair("http.request.method", "POST"));
    event.addKeyValuePair(new KeyValuePair("http.response.status_code", 409));
    event.addKeyValuePair(new KeyValuePair("http.route", "/payments/{code}"));
    event.setTimeStamp(System.currentTimeMillis());
    var encoder = new EcsJsonEncoder();
    encoder.setService("payment-service");
    byte[] encoded = encoder.encode(event);
    assertFalse(new String(encoded, java.nio.charset.StandardCharsets.UTF_8).contains("PRIVATE_FIXTURE"));
    java.nio.file.Files.write(java.nio.file.Path.of("target/ecs-fixture.json"), encoded);
  }
}
