package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.repository.ContainerCargoManifestItemRepository;
import com.ccadro.asset.repository.PreTripInspectionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

class ContainerControlEvidenceTest {
    @Test
    void confirmationSnapshotRetainsOriginalAssignmentAfterProfileChanges() {
        var cargo = mock(ContainerCargoManifestItemRepository.class);
        var service = new ContainerControlEvidence(
                cargo,
                mock(PreTripInspectionRepository.class),
                mock(com.ccadro.asset.repository.ContainerSafetyInspectionRepository.class),
                new ObjectMapper(),
                mock(com.ccadro.asset.warehouse.WarehouseService.class));
        var container = Container.builder()
                .containerCode("TEST")
                .assignedShipmentCode("SHIP-A")
                .driverName("Original driver")
                .status(ContainerStatus.ASSIGNED)
                .build();
        when(cargo.findByContainerCodeOrderByItemCodeAsc("TEST")).thenReturn(List.of());
        String stored = service.capture(container, "PREPARATION");
        container.setDriverName("Replacement driver");
        container.setAssignedShipmentCode("SHIP-B");
        var original = service.read(stored);
        assertTrue(original.stream()
                .anyMatch(field ->
                        field.label().equals("Vận đơn") && field.value().equals("SHIP-A")));
        assertTrue(original.stream()
                .anyMatch(
                        field -> field.label().equals("Tài xế") && field.value().equals("Original driver")));
        assertFalse(original.stream().anyMatch(field -> field.value().equals("Replacement driver")));
    }

    @Test
    void oldConfirmationHasNoFabricatedEvidence() {
        var service = new ContainerControlEvidence(
                mock(ContainerCargoManifestItemRepository.class),
                mock(PreTripInspectionRepository.class),
                mock(com.ccadro.asset.repository.ContainerSafetyInspectionRepository.class),
                new ObjectMapper(),
                mock(com.ccadro.asset.warehouse.WarehouseService.class));
        assertTrue(service.read(null).isEmpty());
    }
}
