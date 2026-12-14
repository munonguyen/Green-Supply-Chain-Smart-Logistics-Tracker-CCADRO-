package com.ccadro.notification.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.service.EmergencyNotificationService;
import com.ccadro.notification.service.TransactionalEmailService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class InternalDispatchTest {
  @Test
  void missingConfigurationOrWrongTokenCannotDispatch() {
    var service = mock(EmergencyNotificationService.class);
    var controller =
        new EmergencyNotificationController(service, mock(TransactionalEmailService.class));
    var event = new EmergencyNotificationEvent();
    assertThrows(
        ResponseStatusException.class,
        () -> controller.dispatchNotification(event, "test-internal"));
    ReflectionTestUtils.setField(controller, "internalToken", "test-internal");
    assertThrows(ResponseStatusException.class, () -> controller.dispatchNotification(event, null));
    assertThrows(
        ResponseStatusException.class, () -> controller.dispatchNotification(event, "wrong"));
    verifyNoInteractions(service);
    controller.dispatchNotification(event, "test-internal");
    verify(service).dispatchEmergencyNotification(event);
  }
}
