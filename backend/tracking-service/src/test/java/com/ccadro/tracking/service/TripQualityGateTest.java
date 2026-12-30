package com.ccadro.tracking.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.tracking.configuration.CcadroProperties;
import com.ccadro.tracking.controller.dto.IngestTelemetryRequest;
import com.ccadro.tracking.entity.*;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.mapper.TrackingMapper;
import com.ccadro.tracking.repository.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.*;

class TripQualityGateTest {
  final TripRepository trips = mock(TripRepository.class);
  final TelemetryEventRepository events = mock(TelemetryEventRepository.class);
  final TrackingMapper mapper = mock(TrackingMapper.class);
  final DeviationDetectionService deviations = mock(DeviationDetectionService.class);
  final TelemetryIngestionService ingestion =
      new TelemetryIngestionService(
          events,
          trips,
          mapper,
          new CcadroProperties(),
          deviations,
          mock(RerouteProposalService.class));
  final Trip trip = new Trip();
  final GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
  final Instant now = Instant.now();

  @BeforeEach
  void setup() {
    trip.setId(UUID.randomUUID());
    trip.setVehicleId(UUID.randomUUID());
    trip.setStatus("EN_ROUTE");
    trip.setStartTime(now.minusSeconds(600));
    trip.setActualDistanceMeters(new BigDecimal("1000"));
    when(trips.findForDeviceTelemetry(trip.getId())).thenReturn(Optional.of(trip));
    when(mapper.toEntity(any(IngestTelemetryRequest.class)))
        .thenAnswer(
            i -> {
              var r = (IngestTelemetryRequest) i.getArgument(0);
              var e = new TelemetryEvent();
              e.setTripId(r.getTripId());
              e.setTimestamp(r.getTimestamp());
              e.setLocationGeom(
                  geometry.createPoint(new Coordinate(r.getLongitude(), r.getLatitude())));
              return e;
            });
    when(events.save(any())).thenAnswer(i -> i.getArgument(0));
  }

  IngestTelemetryRequest point(Instant time, double longitude) {
    var r = new IngestTelemetryRequest();
    r.setTripId(trip.getId());
    r.setTimestamp(time);
    r.setLatitude(10.0);
    r.setLongitude(longitude);
    r.setSpeedKmh(BigDecimal.TEN);
    return r;
  }

  @Test
  void staleFutureAndPhysicallyImpossiblePointsDoNotInflateDistanceOrTriggerAlerts() {
    var previous = new TelemetryEvent();
    previous.setTimestamp(now.minusSeconds(60));
    previous.setLocationGeom(geometry.createPoint(new Coordinate(106, 10)));
    when(events.findFirstByTripIdAndQualityPassedTrueOrderByTimestampDesc(trip.getId()))
        .thenReturn(Optional.of(previous));
    assertFalse(ingestion.ingestTelemetry(point(now.minusSeconds(61), 106.1)).getQualityPassed());
    assertFalse(ingestion.ingestTelemetry(point(now.plusSeconds(121), 106.1)).getQualityPassed());
    assertFalse(ingestion.ingestTelemetry(point(now.minusSeconds(59), 107.0)).getQualityPassed());
    assertEquals(new BigDecimal("1000"), trip.getActualDistanceMeters());
    verifyNoInteractions(deviations);
    verify(trips, never()).save(any());
  }

  @Test
  void gpsCannotStartAScheduledTrip() {
    trip.setStatus("SCHEDULED");
    assertThrows(AppException.class, () -> ingestion.ingestTelemetry(point(now, 106)));
    assertEquals("SCHEDULED", trip.getStatus());
    verify(events, never()).save(any());
  }

  @Test
  void completingRequiresDepartureGpsAndArrivalAndRetryPreservesEndTime() {
    var service = new TripService(trips);
    assertThrows(AppException.class, () -> service.completeTrip(trip.getId()));
    trip.setArrivalStatus("ARRIVED_AT_DESTINATION");
    trip.setArrivedAt(now);
    when(trips.save(trip)).thenReturn(trip);
    service.completeTrip(trip.getId());
    Instant end = trip.getEndTime();
    service.completeTrip(trip.getId());
    assertEquals(end, trip.getEndTime());
    verify(trips, times(1)).save(trip);
  }

  @Test
  void malformedCoordinatesAreRejectedBeforeSpatialPersistence() {
    var invalid = point(now, 106);
    invalid.setLatitude(91.0);
    assertThrows(AppException.class, () -> ingestion.ingestTelemetry(invalid));
    invalid.setLatitude(Double.NaN);
    assertThrows(AppException.class, () -> ingestion.ingestTelemetry(invalid));
    verify(events, never()).save(any());
    verifyNoInteractions(mapper, deviations);
  }
}
