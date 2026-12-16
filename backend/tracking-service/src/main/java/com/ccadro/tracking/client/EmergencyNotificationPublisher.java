package com.ccadro.tracking.client;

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
    public void publishDeviationEmergency(
            UUID tripId, UUID alertId, String severity, Double distanceMeters, Double latitude, Double longitude) {

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", "DEVIATION_" + severity);
        payload.put("severity", "RED".equalsIgnoreCase(severity) ? "CRITICAL" : "WARNING");
        payload.put("sourceService", "tracking-service");
        payload.put("targetRole", "DISPATCHER");
        payload.put("tripId", tripId);
        payload.put("referenceId", alertId);
        boolean isRed = "RED".equalsIgnoreCase(severity);
        String titlePrefix =
                isRed ? "[BÁO ĐỘNG ĐỎ UC09] Xe lệch hành lang " : "[CẢNH BÁO VÀNG UC09] Xe lệch hành lang ";
        String thresholdLabel = isRed ? "m (> 200m)" : "m (> 50m)";
        payload.put("title", titlePrefix + Math.round(distanceMeters != null ? distanceMeters : 0) + thresholdLabel);
        payload.put(
                "message",
                "Phát hiện 3 điểm GPS hợp lệ liên tiếp vượt ngưỡng an toàn. Đã kích hoạt đánh giá đổi tuyến"
                        + " động (UC10).");
        payload.put("latitude", latitude);
        payload.put("longitude", longitude);
        payload.put(
                "metadataJson",
                "{\"deviationMeters\":"
                        + (distanceMeters != null ? distanceMeters : 0)
                        + ",\"severity\":\""
                        + severity
                        + "\"}");

        com.ccadro.messaging.EmergencyRelay.enqueue(
                jdbc,
                objectMapper,
                com.ccadro.messaging.JdbcRelayQueue.Queue.TRACKING_ALERT,
                "tracking-service",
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
                com.ccadro.messaging.JdbcRelayQueue.Queue.TRACKING_ALERT,
                notificationServiceUrl,
                kafkaEnabled,
                internalToken);
    }
}
