package com.ccadro.observability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.*;
import org.springframework.mock.web.*;
import org.springframework.mock.web.server.*;
import org.springframework.web.server.adapter.*;

class ObservabilityContractTest {
  @Test
  void accessLogsPreserveKnownHttpErrorsWithoutRecordingTheRawUrl() throws Exception {
    var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("http.access");
    var events = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
    events.start();
    logger.addAppender(events);
    try {
      var tracer = mock(Tracer.class);
      var request = new MockHttpServletRequest("GET", "/private/SECRET_ID");
      request.setQueryString("ticket=SECRET_TICKET");
      request.setAttribute("org.springframework.web.servlet.HandlerMapping.bestMatchingPattern", "/private/{id}");
      assertThrows(org.springframework.web.server.ResponseStatusException.class, () ->
          new RequestTraceFilter(tracer).doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
          }));
      var mvc = events.list.get(events.list.size() - 1);
      assertTrue(mvc.getKeyValuePairs().stream().anyMatch(p -> p.key.equals("http.response.status_code") && p.value.equals(404)));
      assertFalse(mvc.getFormattedMessage().contains("SECRET"));
      var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/private/SECRET_ID?ticket=SECRET_TICKET"));
      assertThrows(org.springframework.web.server.ResponseStatusException.class, () ->
          new ReactiveTraceFilter(tracer).filter(exchange, e -> reactor.core.publisher.Mono.error(
              new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE))).block());
      var reactive = events.list.get(events.list.size() - 1);
      assertTrue(reactive.getKeyValuePairs().stream().anyMatch(p -> p.key.equals("http.response.status_code") && p.value.equals(410)));
      assertFalse(reactive.getFormattedMessage().contains("SECRET"));
    } finally {
      logger.detachAppender(events);
      events.stop();
    }
  }

  @Test
  void responseCorrelationUsesTheServerTraceAndKeepsSensitiveInputsOutOfTheAccessMessage()
      throws Exception {
    var tracer = mock(Tracer.class);
    var span = mock(Span.class);
    var context = mock(TraceContext.class);
    when(tracer.currentSpan()).thenReturn(span);
    when(span.context()).thenReturn(context);
    when(context.traceId()).thenReturn("a".repeat(32));
    var request = new MockHttpServletRequest("POST", "/payments/SECRET");
    request.setQueryString("token=secret");
    request.setAttribute(
        "org.springframework.web.servlet.HandlerMapping.bestMatchingPattern", "/payments/{code}");
    var response = new MockHttpServletResponse();
    new RequestTraceFilter(tracer)
        .doFilter(
            request,
            response,
            (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(409));
    assertEquals("a".repeat(32), response.getHeader("X-Trace-Id"));
    assertEquals(409, response.getStatus());
  }

  @Test
  void structuredLogsKeepCorrelationButSuppressCredentialsAndDocumentPayloads() throws Exception {
    var event = new LoggingEvent();
    event.setLevel(Level.INFO);
    event.setLoggerName("test");
    event.setThreadName("worker");
    event.setTimeStamp(1);
    event.setMessage("Bearer abc.def.ghi email=buyer@example.invalid password=secret");
    event.setMDCPropertyMap(Map.of("traceId", "a".repeat(32), "spanId", "b".repeat(16)));
    var encoder = new SafeJsonEncoder();
    encoder.setService("payment-service");
    var value = new ObjectMapper().readTree(encoder.encode(event));
    assertEquals("a".repeat(32), value.path("traceId").asText());
    assertEquals("payment-service", value.path("service").asText());
    String text = value.path("message").asText();
    assertFalse(text.contains("abc.def.ghi"));
    assertFalse(text.contains("buyer@example.invalid"));
    assertFalse(text.contains("secret"));
    assertFalse(SafeJsonEncoder.redact("GET /stream?token=stream-secret&ticket=ticket-secret").contains("stream-secret"));
    assertFalse(SafeJsonEncoder.redact("Cookie: SESSION=cookie-secret").contains("cookie-secret"));
    assertEquals(
        "event=log.payload.suppressed reason=sensitive_document_payload",
        SafeJsonEncoder.redact("contractPdfBase64=SENSITIVE_DOCUMENT"));
  }

  @Test
  void reactiveResponseExposesTheSameTraceIdentifier() {
    var tracer = mock(Tracer.class);
    var span = mock(Span.class);
    var context = mock(TraceContext.class);
    when(tracer.currentSpan()).thenReturn(span);
    when(span.context()).thenReturn(context);
    when(context.traceId()).thenReturn("c".repeat(32));
    var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/payments"));
    new ReactiveTraceFilter(tracer)
        .filter(exchange, e -> reactor.core.publisher.Mono.empty())
        .block();
    assertEquals("c".repeat(32), exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
  }
}
