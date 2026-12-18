package com.ccadro.shipment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.mapper.ShipmentMapper;
import com.ccadro.shipment.repository.ShipmentRepository;

class ShipmentArchivalTest {
    @Test
    void newShipmentCanBeArchivedButActiveOrReservedCannot() {
        var repository = mock(ShipmentRepository.class);
        var service = new ShipmentService(repository, mock(ShipmentMapper.class), mock(DispatchOrderService.class));
        UUID id = UUID.randomUUID();
        var shipment =
                Shipment.builder().id(id).status("PENDING").isDeleted(false).build();
        when(repository.findForDispatch(id)).thenReturn(Optional.of(shipment));
        service.softDeleteShipment(id, "operator");
        assertTrue(shipment.getIsDeleted());
        shipment.setIsDeleted(false);
        clearInvocations(repository);
        for (String status : List.of("DISPATCHED", "IN_TRANSIT", "DELIVERED")) {
            shipment.setStatus(status);
            assertThrows(ResponseStatusException.class, () -> service.softDeleteShipment(id, "operator"));
        }
        shipment.setStatus("PLANNED");
        when(repository.countOpenOperations(id)).thenReturn(1L);
        assertThrows(ResponseStatusException.class, () -> service.softDeleteShipment(id, "operator"));
        assertFalse(shipment.getIsDeleted());
        verify(repository, never()).save(any());
    }

    @Test
    void hidingAnInvoiceDoesNotAllowClosingUnresolvedShipmentMoney() {
        var repository = mock(ShipmentRepository.class);
        var service = new ShipmentService(repository, mock(ShipmentMapper.class), mock(DispatchOrderService.class));
        UUID id = UUID.randomUUID();
        var shipment = Shipment.builder()
                .id(id)
                .shipmentCode("SHIP-MONEY")
                .status("PENDING")
                .isDeleted(false)
                .build();
        when(repository.findForDispatch(id)).thenReturn(Optional.of(shipment));
        when(repository.countUnresolvedPayments("SHIP-MONEY")).thenReturn(1L);
        assertThrows(ResponseStatusException.class, () -> service.softDeleteShipment(id, "operator"));
        assertFalse(shipment.getIsDeleted());
        verify(repository, never()).save(any());
        when(repository.countUnresolvedPayments("SHIP-MONEY")).thenReturn(0L);
        service.softDeleteShipment(id, "operator");
        assertTrue(shipment.getIsDeleted());
    }
}
