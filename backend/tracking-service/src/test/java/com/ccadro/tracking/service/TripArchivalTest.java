package com.ccadro.tracking.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.tracking.dto.request.CreateTripRequest;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.TripRepository;

class TripArchivalTest {
    @Test
    void retryCannotReactivateAHiddenLegacyTrip() {
        var repository = mock(TripRepository.class);
        var service = new TripService(
                org.mockito.Mockito.mock(com.ccadro.tracking.repository.custom.TripRepositoryCustom.class),
                repository,
                org.mockito.Mockito.mock(FleetTelemetryService.class),
                org.mockito.Mockito.mock(FleetTelemetryStreamService.class));
        UUID shipment = UUID.randomUUID();
        var trip = new Trip();
        trip.setIsDeleted(true);
        trip.setStatus("SCHEDULED");
        when(repository.findByShipmentId(shipment)).thenReturn(Optional.of(trip));
        var request = new CreateTripRequest();
        request.setShipmentId(shipment);
        assertEquals(
                409,
                assertThrows(ResponseStatusException.class, () -> service.createOrGetTrip(request))
                        .getStatusCode()
                        .value());
        verify(repository, never()).save(any());
    }

    @Test
    void activeTripCannotBeHiddenAndRetryCannotReassignIt() {
        var repository = mock(TripRepository.class);
        var service = new TripService(
                org.mockito.Mockito.mock(com.ccadro.tracking.repository.custom.TripRepositoryCustom.class),
                repository,
                org.mockito.Mockito.mock(FleetTelemetryService.class),
                org.mockito.Mockito.mock(FleetTelemetryStreamService.class));
        UUID id = UUID.randomUUID(), shipment = UUID.randomUUID();
        var trip = new Trip();
        trip.setId(id);
        trip.setShipmentId(shipment);
        trip.setStatus("SCHEDULED");
        trip.setVehicleId(UUID.randomUUID());
        trip.setDriverId(UUID.randomUUID());
        when(repository.findForDeviceTelemetry(id)).thenReturn(Optional.of(trip));
        for (String status : List.of("SCHEDULED", "EN_ROUTE", "DELAYED", "DELIVERED")) {
            trip.setStatus(status);
            assertEquals(
                    409,
                    assertThrows(ResponseStatusException.class, () -> service.softDeleteTrip(id, "admin"))
                            .getStatusCode()
                            .value());
        }
        when(repository.findByShipmentId(shipment)).thenReturn(Optional.of(trip));
        var request = new CreateTripRequest();
        request.setShipmentId(shipment);
        request.setVehicleId(UUID.randomUUID());
        request.setDriverId(trip.getDriverId());
        assertThrows(ResponseStatusException.class, () -> service.createOrGetTrip(request));
        verify(repository, never()).save(any());
        trip.setStatus("COMPLETED");
        service.softDeleteTrip(id, "admin");
        assertTrue(trip.getIsDeleted());
    }
}
