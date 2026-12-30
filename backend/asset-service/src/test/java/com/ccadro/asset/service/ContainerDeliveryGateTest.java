package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.exception.AppException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ContainerDeliveryGateTest {
  @Test
  void containerCannotReleaseEquipmentWithoutCommittedTripPodOrMatchingRecipient() {
    var jdbc = mock(JdbcTemplate.class);
    var gate = new ContainerDeliveryGate(jdbc);
    var container = new Container();
    container.setAssignedShipmentId(UUID.randomUUID());
    container.setAssignedVehicleId(UUID.randomUUID());
    container.setAssignedDriverId(UUID.randomUUID());
    assertThrows(AppException.class, () -> gate.require(container, "Receiver"));
    when(jdbc.queryForList(
            anyString(),
            eq(container.getAssignedShipmentId()),
            eq(container.getAssignedVehicleId()),
            eq(container.getAssignedDriverId())))
        .thenReturn(
            List.of(
                Map.of(
                    "recipient_name", "Receiver", "signature_url", "validated immutable proof")));
    assertThrows(AppException.class, () -> gate.require(container, "Another person"));
    var delivery = gate.require(container, "Receiver");
    assertEquals("Receiver", delivery.recipient());
    assertTrue(delivery.signatureReference().matches("SHA256:[0-9a-f]{64}"));
  }
}
