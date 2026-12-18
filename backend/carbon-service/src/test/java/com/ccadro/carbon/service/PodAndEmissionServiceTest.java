package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.*;
import org.mapstruct.factory.Mappers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.entity.EmissionFactor;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.mapper.PodMapper;
import com.ccadro.carbon.repository.EmissionCalculationRepository;
import com.ccadro.carbon.repository.EmissionFactorRepository;
import com.ccadro.carbon.repository.ProofOfDeliveryRepository;
import com.ccadro.carbon.repository.custom.PodRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

class PodAndEmissionServiceTest {
    final EmissionFactorRepository factors = mock(EmissionFactorRepository.class);
    final EmissionCalculationRepository results = mock(EmissionCalculationRepository.class);
    final TripCarbonAccess access = mock(TripCarbonAccess.class);
    final UUID tripId = UUID.randomUUID(), shipmentId = UUID.randomUUID();
    final CarbonMapper mapper = Mappers.getMapper(CarbonMapper.class);
    final EmissionAccountingService service =
            new EmissionAccountingService(factors, results, mapper, new CcadroProperties(), access, new ObjectMapper());
    Map<String, Object> context;

    @BeforeEach
    void setup() {
        context = new HashMap<>(Map.of(
                "shipment_id",
                shipmentId,
                "status",
                "COMPLETED",
                "fuel_type",
                "DIESEL",
                "cargo_weight_tons",
                new BigDecimal("5"),
                "declared_distance_km",
                new BigDecimal("120"),
                "empty_running_distance_km",
                new BigDecimal("20"),
                "end_time",
                Timestamp.from(Instant.parse("2026-11-30T23:00:00Z"))));
        when(access.context(tripId, "driver", "ROLE_DRIVER", true)).thenReturn(context);
        when(results.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    EmissionCalculationRequest fuel() {
        return EmissionCalculationRequest.builder()
                .tripId(tripId)
                .calculationType("POST_TRIP_ACCOUNTING")
                .fuelConsumedLiters(new BigDecimal("100"))
                .fuelEvidenceReference("Tank balance covers whole trip")
                .build();
    }

    @Test
    void declaredDieselUsesWholeTripLitersOnceAndDoesNotInventCo2e() {
        var r = service.calculateGlecV3Emissions(fuel(), "driver", "ROLE_DRIVER");
        assertEquals(new BigDecimal("269.7197"), r.getTtwCo2Kg());
        assertNull(r.getWtwCo2eKg());
        assertNull(r.getTotalCo2eKg());
        assertEquals("TTW_CO2", r.getAccountingBoundary());
        assertEquals(new BigDecimal("20"), r.getEmptyRunningDistanceKm());
        assertEquals("DECLARED_INPUT", r.getDataQualityTier());
        assertNotNull(r.getFactorSource());
        assertEquals(Instant.parse("2026-11-30T23:00:00Z"), r.getActivityEndedAt());
    }

    @Test
    void postTripRequiresCompletionAndFuelEvidence() {
        context.put("status", "EN_ROUTE");
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.calculateGlecV3Emissions(fuel(), "driver", "ROLE_DRIVER"))
                        .getStatusCode()
                        .value());
        context.put("status", "COMPLETED");
        var missing = fuel();
        missing.setFuelConsumedLiters(null);
        assertThrows(
                IllegalArgumentException.class,
                () -> service.calculateGlecV3Emissions(missing, "driver", "ROLE_DRIVER"));
        var request = fuel();
        request.setTotalDistanceKm(new BigDecimal("999"));
        final var changed = request;
        assertThrows(
                IllegalArgumentException.class,
                () -> service.calculateGlecV3Emissions(changed, "driver", "ROLE_DRIVER"));
    }

    @Test
    void unsupportedFuelSupersedesOldResultRatherThanLeavingAReportableNumber() {
        context.put("fuel_type", "ELECTRIC");
        var old = new EmissionCalculation();
        old.setVersionNumber(1);
        old.setCalculationType("POST_TRIP_ACCOUNTING");
        when(results.findByTripId(tripId)).thenReturn(List.of(old));
        var r = service.calculateGlecV3Emissions(fuel(), "driver", "ROLE_DRIVER");
        assertEquals("BLOCKED", r.getCalculationStatus());
        assertNull(r.getFactorVersion(), "No factor was applied to a blocked result");
        assertNull(r.getTtwCo2Kg());
        assertEquals("SUPERSEDED", old.getCalculationStatus());
        assertEquals(2, r.getVersionNumber());
    }

    @Test
    void missingOrAmbiguousPlanningMetadataDoesNotPickAnArbitraryFactor() {
        assertTrue(service.resolveEmissionFactor(null, null).isEmpty());
        var f = new EmissionFactor();
        f.setFuelType("DIESEL");
        f.setEuroStandard("EURO_5");
        f.setDefaultTonneKmFactor(new BigDecimal(".08"));
        f.setEmptyFactorKgPerKm(new BigDecimal(".55"));
        f.setSourceReference("Synthetic");
        when(factors.findAll()).thenReturn(List.of(f, f));
        assertTrue(service.resolveEmissionFactor("DIESEL", "EURO_5").isEmpty());
        f.setDefaultTonneKmFactor(new BigDecimal("-.08"));
        when(factors.findAll()).thenReturn(List.of(f));
        assertTrue(service.resolveEmissionFactor("DIESEL", "EURO_5").isEmpty());
    }

    @Test
    void deliveryIsSeparateFromCompletionAndDistanceIsDeclared() {
        context.put("status", "EN_ROUTE");
        var pods = mock(ProofOfDeliveryRepository.class);
        var jdbc = mock(JdbcTemplate.class);
        when(pods.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        var podService =
                new PodService(new PodRepositoryCustomImpl(jdbc), pods, Mappers.getMapper(PodMapper.class), access);
        var response = podService.submit(
                PodSubmissionRequest.builder()
                        .tripId(tripId)
                        .shipmentId(shipmentId)
                        .recipientName("Receiver")
                        .actualDistanceKm(new BigDecimal("100"))
                        .build(),
                "driver",
                "ROLE_DRIVER");
        assertEquals("DRIVER_DECLARED", response.getDistanceSource());
        verify(jdbc).update(contains("status='DELIVERED'"), eq(tripId));
        verifyNoInteractions(results);
    }

    @Test
    void podRejectsMismatchedShipment() {
        var pods = mock(ProofOfDeliveryRepository.class);
        var jdbc = mock(JdbcTemplate.class);
        var p = new PodService(new PodRepositoryCustomImpl(jdbc), pods, Mappers.getMapper(PodMapper.class), access);
        assertEquals(
                422,
                assertThrows(
                                ResponseStatusException.class,
                                () -> p.submit(
                                        PodSubmissionRequest.builder()
                                                .tripId(tripId)
                                                .shipmentId(UUID.randomUUID())
                                                .build(),
                                        "driver",
                                        "ROLE_DRIVER"))
                        .getStatusCode()
                        .value());
        verifyNoInteractions(pods, jdbc);
    }
}
