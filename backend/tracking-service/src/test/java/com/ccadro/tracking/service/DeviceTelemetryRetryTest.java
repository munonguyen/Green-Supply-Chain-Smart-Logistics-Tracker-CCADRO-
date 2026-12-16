package com.ccadro.tracking.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ccadro.tracking.configuration.CcadroProperties;
import com.ccadro.tracking.controller.dto.IngestTelemetryRequest;
import com.ccadro.tracking.entity.TelemetryEvent;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.mapper.TrackingMapper;
import com.ccadro.tracking.repository.TelemetryEventRepository;
import com.ccadro.tracking.repository.TripRepository;

class DeviceTelemetryRetryTest {
    @Test
    void retryReturnsOriginalPointWithoutAddingDistanceOrAlerts() {
        var events = mock(TelemetryEventRepository.class);
        var trips = mock(TripRepository.class);
        var mapper = mock(TrackingMapper.class);
        var deviation = mock(DeviationDetectionService.class);
        var reroute = mock(RerouteProposalService.class);
        var service =
                new TelemetryIngestionService(events, trips, mapper, mock(CcadroProperties.class), deviation, reroute);
        var request = new IngestTelemetryRequest();
        request.setTripId(UUID.randomUUID());
        request.setExternalEventId(UUID.randomUUID());
        var existing = new TelemetryEvent();
        existing.setTripId(request.getTripId());
        when(trips.findForDeviceTelemetry(request.getTripId())).thenReturn(Optional.of(new Trip()));
        when(events.findByExternalEventId(request.getExternalEventId())).thenReturn(Optional.of(existing));
        assertSame(existing, service.ingestTelemetry(request));
        verify(events, never()).save(any());
        verifyNoInteractions(mapper, deviation, reroute);
    }

    @Test
    void externalPacketIdCannotBeReusedOnAnotherTrip() {
        var events = mock(TelemetryEventRepository.class);
        var trips = mock(TripRepository.class);
        var service = new TelemetryIngestionService(
                events,
                trips,
                mock(TrackingMapper.class),
                mock(CcadroProperties.class),
                mock(DeviationDetectionService.class),
                mock(RerouteProposalService.class));
        var request = new IngestTelemetryRequest();
        request.setTripId(UUID.randomUUID());
        request.setExternalEventId(UUID.randomUUID());
        var existing = new TelemetryEvent();
        existing.setTripId(UUID.randomUUID());
        when(trips.findForDeviceTelemetry(request.getTripId())).thenReturn(Optional.of(new Trip()));
        when(events.findByExternalEventId(request.getExternalEventId())).thenReturn(Optional.of(existing));
        assertThrows(AppException.class, () -> service.ingestTelemetry(request));
        verify(events, never()).save(any());
    }

    @Test
    void queuedPacketCannotBeAppliedToAReplacementRouteOnTheSameTrip() {
        var trips = mock(TripRepository.class);
        var events = mock(TelemetryEventRepository.class);
        var mapper = mock(TrackingMapper.class);
        var service = new TelemetryIngestionService(
                events,
                trips,
                mapper,
                mock(CcadroProperties.class),
                mock(DeviationDetectionService.class),
                mock(RerouteProposalService.class));
        var trip = new Trip();
        trip.setStatus("EN_ROUTE");
        trip.setVehicleId(UUID.randomUUID());
        trip.setActiveRouteVersionId(UUID.randomUUID());
        var request = new IngestTelemetryRequest();
        request.setTripId(UUID.randomUUID());
        request.setVehicleId(trip.getVehicleId());
        request.setExternalEventId(UUID.randomUUID());
        request.setRouteVersionId(UUID.randomUUID());
        when(trips.findForDeviceTelemetry(request.getTripId())).thenReturn(Optional.of(trip));

        assertThrows(AppException.class, () -> service.ingestTelemetry(request));
        verifyNoInteractions(mapper);
        verify(events, never()).save(any());
    }

    @Test
    void legacyGpsCannotStartScheduledTripOrUseAnotherVehicle() {
        var trips = mock(TripRepository.class);
        var events = mock(TelemetryEventRepository.class);
        var mapper = mock(TrackingMapper.class);
        var service = new TelemetryIngestionService(
                events,
                trips,
                mapper,
                mock(CcadroProperties.class),
                mock(DeviationDetectionService.class),
                mock(RerouteProposalService.class));
        var trip = new Trip();
        trip.setStatus("SCHEDULED");
        trip.setVehicleId(UUID.randomUUID());
        var request = new IngestTelemetryRequest();
        request.setTripId(UUID.randomUUID());
        request.setVehicleId(trip.getVehicleId());
        request.setSpeedKmh(java.math.BigDecimal.TEN);
        when(trips.findForDeviceTelemetry(request.getTripId())).thenReturn(Optional.of(trip));
        assertThrows(AppException.class, () -> service.ingestTelemetry(request));
        assertEquals("SCHEDULED", trip.getStatus());
        assertNull(trip.getStartTime());
        trip.setStatus("EN_ROUTE");
        request.setVehicleId(UUID.randomUUID());
        assertThrows(AppException.class, () -> service.ingestTelemetry(request));
        verifyNoInteractions(mapper);
        verify(events, never()).save(any());
    }
}
