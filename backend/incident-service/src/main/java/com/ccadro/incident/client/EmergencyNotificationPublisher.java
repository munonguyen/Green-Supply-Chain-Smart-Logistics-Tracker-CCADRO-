package com.ccadro.incident.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class EmergencyNotificationPublisher {

    KafkaTemplate<String, String> kafkaTemplate;
    ObjectMapper objectMapper;
    org.springframework.jdbc.core.JdbcTemplate jdbc;
    com.ccadro.messaging.JdbcRelayQueue queue;

    @NonFinal
    @Value("${ccadro.kafka.emergency-topic:ccadro.emergency.notifications}")
    String emergencyTopic;

    @NonFinal
    @Value("${ccadro.notification.service-url:${NOTIFICATION_SERVICE_URL:http://localhost:8087}}")
    String notificationServiceUrl;

    @org.springframework.transaction.annotation.Transactional
    public void publishEmergencyEvent(
            String eventType,
            String severity,
            String targetRole,
            UUID tripId,
            UUID referenceId,
            String title,
            String message,
            Double latitude,
            Double longitude,
            String metadataJson) {

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", eventType);
        payload.put("severity", severity);
        payload.put("sourceService", "incident-service");
        payload.put("targetRole", targetRole);
        payload.put("tripId", tripId);
        payload.put("referenceId", referenceId);
        payload.put("title", title);
        payload.put("message", message);
        payload.put("latitude", latitude);
        payload.put("longitude", longitude);
        payload.put("metadataJson", metadataJson != null ? metadataJson : "{}");

        com.ccadro.messaging.EmergencyRelay.enqueue(
                jdbc,
                objectMapper,
                com.ccadro.messaging.JdbcRelayQueue.Queue.INCIDENT_ALERT,
                "incident-service",
                emergencyTopic,
                payload);
    }

    @NonFinal
    @Value("${ccadro.alerts.kafka-enabled:${CCADRO_ALERT_KAFKA_ENABLED:${SPRING_KAFKA_LISTENER_AUTO_STARTUP:true}}}")
    boolean kafkaEnabled = true;

    @NonFinal
    @Value("${ccadro.internal-token:${CCADRO_INTERNAL_TOKEN:}}")
    String internalToken = "";

    @org.springframework.scheduling.annotation.Scheduled(fixedDelayString = "${ccadro.alerts.poll-ms:5000}")
    public void publishPendingAlerts() {
        com.ccadro.messaging.EmergencyRelay.publish(
                queue,
                objectMapper,
                kafkaTemplate,
                com.ccadro.messaging.JdbcRelayQueue.Queue.INCIDENT_ALERT,
                notificationServiceUrl,
                kafkaEnabled,
                internalToken);
    }
}
