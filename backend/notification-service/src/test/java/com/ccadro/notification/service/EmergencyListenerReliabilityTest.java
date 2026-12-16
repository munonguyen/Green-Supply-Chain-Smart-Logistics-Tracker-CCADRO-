package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.listener.EmergencyNotificationKafkaListener;
import com.ccadro.observability.PermanentMessageException;
import com.fasterxml.jackson.databind.ObjectMapper;

class EmergencyListenerReliabilityTest {
    static final String VALID =
            "{\"eventType\":\"AUDIT\",\"title\":\"Synthetic alert\",\"message\":\"Synthetic message\"}";

    @Test
    void sqlFailuresEscapeSoOffsetsAreNotAcknowledgedAsSuccess() {
        var service = mock(EmergencyNotificationService.class);
        when(service.dispatchEmergencyNotification(any())).thenThrow(new IllegalStateException("SQL unavailable"));
        var listener = new EmergencyNotificationKafkaListener(service, new ObjectMapper());
        assertThrows(IllegalStateException.class, () -> listener.onEmergencyEventMessage(VALID));
    }

    @Test
    void invalidMessagesArePermanentAndLegacyRecordsKeepTheSameReplayId() {
        var service = mock(EmergencyNotificationService.class);
        var listener = new EmergencyNotificationKafkaListener(service, new ObjectMapper());
        assertThrows(PermanentMessageException.class, () -> listener.onEmergencyEventMessage("{}"));
        var record = new ConsumerRecord<String, String>("audit", 0, 9, "key", VALID);
        listener.onRecord(record);
        listener.onRecord(record);
        var events = ArgumentCaptor.forClass(EmergencyNotificationEvent.class);
        verify(service, times(2)).dispatchEmergencyNotification(events.capture());
        assertNotNull(events.getAllValues().get(0).getEventId());
        assertEquals(
                events.getAllValues().get(0).getEventId(),
                events.getAllValues().get(1).getEventId());
    }
}
