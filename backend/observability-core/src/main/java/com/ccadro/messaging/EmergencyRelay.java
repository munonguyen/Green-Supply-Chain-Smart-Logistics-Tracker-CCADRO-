package com.ccadro.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.RestClient;

/** Durable alerts replace unbounded common-pool tasks. Both delivery paths carry the same ID. */
public final class EmergencyRelay {
  private EmergencyRelay() {}

  public static UUID enqueue(
      JdbcTemplate jdbc,
      ObjectMapper json,
      JdbcRelayQueue.Queue kind,
      String source,
      String topic,
      Map<String, Object> fields) {
    if (kind != JdbcRelayQueue.Queue.TRACKING_ALERT && kind != JdbcRelayQueue.Queue.INCIDENT_ALERT)
      throw new IllegalArgumentException("Not an alert queue");
    Object reference = fields.get("referenceId");
    UUID id =
        reference == null
            ? UUID.randomUUID()
            : UUID.nameUUIDFromBytes(
                (source
                        + "|"
                        + fields.get("eventType")
                        + "|"
                        + reference
                        + "|"
                        + fields.get("severity")
                        + "|"
                        + fields.get("targetRole"))
                    .getBytes(StandardCharsets.UTF_8));
    var payload = new LinkedHashMap<>(fields);
    payload.put("eventId", id.toString());
    payload.put("schemaVersion", 1);
    payload.put("sourceService", source);
    try {
      String text = json.writeValueAsString(payload);
      KafkaPayloadLimit.verify(text);
      jdbc.update(
          "INSERT INTO"
              + " outbox_event(id,aggregate_type,aggregate_id,event_type,kafka_topic,payload_json)"
              + " VALUES(?,?,?,?,?,CAST(? AS JSON)) ON DUPLICATE KEY UPDATE id=outbox_event.id",
          id.toString(),
          kind == JdbcRelayQueue.Queue.TRACKING_ALERT ? "TRACKING_ALERT" : "INCIDENT_ALERT",
          reference == null ? id.toString() : reference.toString(),
          fields.get("eventType"),
          topic,
          text);
      return id;
    } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
      throw new IllegalArgumentException("Cannot encode alert", invalid);
    }
  }

  public static void publish(
      JdbcRelayQueue queue,
      ObjectMapper json,
      KafkaTemplate<String, String> kafka,
      JdbcRelayQueue.Queue kind,
      String notificationUrl,
      boolean kafkaEnabled,
      String internalToken) {
    var http = new org.springframework.http.client.SimpleClientHttpRequestFactory();
    http.setConnectTimeout(2000);
    http.setReadTimeout(5000);
    var client = RestClient.builder().baseUrl(notificationUrl).requestFactory(http).build();
    for (var claim : queue.claim(kind)) {
      String text = claim.row().get("payload_json").toString();
      try {
        KafkaPayloadLimit.verify(text);
        var node = json.readTree(text);
        if (kafkaEnabled) {
          try {
            kafka
                .send(
                    claim.row().get("kafka_topic").toString(),
                    node.path("tripId").asText(claim.id().toString()),
                    text)
                .get(5, TimeUnit.SECONDS);
          } catch (Exception unavailable) {
            // Kafka may have accepted before the timeout. Notification's inbox deduplicates
            // HTTP/Kafka.
            client
                .post()
                .uri("/api/v1/notifications/dispatch")
                .header("X-Internal-Token", internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(text)
                .retrieve()
                .toBodilessEntity();
          }
        } else
          client
              .post()
              .uri("/api/v1/notifications/dispatch")
              .header("X-Internal-Token", internalToken)
              .contentType(MediaType.APPLICATION_JSON)
              .body(text)
              .retrieve()
              .toBodilessEntity();
        queue.complete(claim, () -> {});
      } catch (Exception error) {
        queue.fail(
            claim,
            error instanceof com.ccadro.observability.PermanentMessageException ? 1 : 10,
            60,
            error instanceof com.ccadro.observability.PermanentMessageException
                ? error.getMessage()
                : "Alert delivery unavailable");
      }
    }
  }
}
