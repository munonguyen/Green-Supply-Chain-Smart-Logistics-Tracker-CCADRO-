package com.ccadro.notification.listener;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.service.EmergencyNotificationService;
import com.ccadro.observability.PermanentMessageException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class EmergencyNotificationKafkaListener {
    private final EmergencyNotificationService notificationService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${ccadro.kafka.emergency-topic:ccadro.emergency.notifications}",
            groupId = "${spring.kafka.consumer.group-id:notification-service-group}",
            containerFactory = "reliableKafkaListenerContainerFactory")
    public void onRecord(ConsumerRecord<String, String> record) {
        // Old producers did not include eventId. A replay of the same record still has a stable ID.
        UUID legacyId = UUID.nameUUIDFromBytes(
                (record.topic() + "|" + record.partition() + "|" + record.offset()).getBytes(StandardCharsets.UTF_8));
        handle(record.value(), legacyId);
    }

    public void onEmergencyEventMessage(String payload) {
        handle(payload, null);
    }

    private void handle(String payload, UUID legacyId) {
        final EmergencyNotificationEvent event;
        try {
            event = objectMapper.readValue(payload, EmergencyNotificationEvent.class);
            if (event == null
                    || event.getEventType() == null
                    || event.getEventType().isBlank()
                    || event.getTitle() == null
                    || event.getTitle().isBlank()
                    || event.getMessage() == null
                    || event.getMessage().isBlank())
                throw new IllegalArgumentException("Required notification fields missing");
            if (event.getEventId() == null) event.setEventId(legacyId);
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException invalid) {
            throw new PermanentMessageException("Invalid emergency event", invalid);
        }
        // Database failures must reach the container's retry/DLT handler, never become a successful
        // ACK.
        notificationService.dispatchEmergencyNotification(event);
    }
}
