package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.notification.controller.RelayRecoveryController;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class RelayRecoverySecurityTest {
  @Test
  void operatorCannotListOrRetryAndAdminCannotResetPaymentProviderState() {
    var queue = mock(JdbcRelayQueue.class);
    var jdbc = mock(JdbcTemplate.class);
    var controller = new RelayRecoveryController(queue, jdbc);
    var id = UUID.randomUUID();
    assertThrows(ResponseStatusException.class, () -> controller.failed("OPERATOR"));
    assertThrows(
        ResponseStatusException.class,
        () ->
            controller.retry(
                "TRACKING_ALERT",
                id,
                "DRIVER",
                "driver",
                new RelayRecoveryController.Retry("Synthetic")));
    assertThrows(
        ResponseStatusException.class,
        () ->
            controller.retry(
                "PAYMENT_EVIDENCE",
                id,
                "ADMIN",
                "admin",
                new RelayRecoveryController.Retry("Synthetic")));
    verifyNoInteractions(queue, jdbc);
  }
}
