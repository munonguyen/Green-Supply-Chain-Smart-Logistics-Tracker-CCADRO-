package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.entity.EmissionFactor;
import com.ccadro.carbon.entity.ProofOfDelivery;
import com.ccadro.carbon.exception.AppException;
import com.ccadro.carbon.exception.ErrorCode;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.mapper.PodMapper;
import com.ccadro.carbon.repository.EmissionCalculationRepository;
import com.ccadro.carbon.repository.EmissionFactorRepository;
import com.ccadro.carbon.repository.ProofOfDeliveryRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PodAndEmissionServiceTest {

  @Mock EmissionFactorRepository emissionFactorRepository;
  @Mock EmissionCalculationRepository emissionCalculationRepository;
  @Mock ProofOfDeliveryRepository proofOfDeliveryRepository;
  @Mock CarbonMapper carbonMapper;
  @Mock PodMapper podMapper;

  @Test
  void calculateGlecV3Emissions_shouldDistinguishPlanningDafVsActualGpsAndAuditBlockedFactors() {
    CcadroProperties props = new CcadroProperties();
    EmissionAccountingService accountingService =
        new EmissionAccountingService(
            emissionFactorRepository, emissionCalculationRepository, carbonMapper, props);

    EmissionFactor dieselEuro5 = new EmissionFactor();
    dieselEuro5.setFactorCode("DIESEL_EURO5_HDV");
    dieselEuro5.setFuelType("DIESEL");
    dieselEuro5.setEuroStandard("EURO_5");
    dieselEuro5.setDefaultTonneKmFactor(new BigDecimal("0.080000"));
    dieselEuro5.setEmptyFactorKgPerKm(new BigDecimal("0.550000"));
    dieselEuro5.setSourceReference("GLEC_V3_2025");
    dieselEuro5.setActive(true);

    UUID tripId = UUID.randomUUID();
    when(emissionFactorRepository.findAll()).thenReturn(List.of(dieselEuro5));
    when(emissionCalculationRepository.save(any(EmissionCalculation.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(carbonMapper.toResponse(any(EmissionCalculation.class)))
        .thenAnswer(
            inv -> {
              EmissionCalculation ec = inv.getArgument(0);
              EmissionCalculationResponse resp = new EmissionCalculationResponse();
              resp.setTripId(ec.getTripId());
              resp.setCalculationType(ec.getCalculationType());
              resp.setTotalCo2eKg(ec.getTotalCo2eKg());
              resp.setCalculationStatus(ec.getCalculationStatus());
              resp.setVersionNumber(ec.getVersionNumber());
              return resp;
            });

    // 1. Existing v1 PLANNING calculation must be SUPERSEDED by v2 POST_TRIP_ESTIMATE without DAF
    EmissionCalculation priorAccounting = new EmissionCalculation();
    priorAccounting.setCalculationType("POST_TRIP_ESTIMATE");
    priorAccounting.setCalculationStatus("CALCULATED");
    priorAccounting.setVersionNumber(1);
    when(emissionCalculationRepository.findByTripId(tripId)).thenReturn(List.of(priorAccounting));

    EmissionCalculationResponse actualResp =
        accountingService.calculateGlecV3Emissions(
            EmissionCalculationRequest.builder()
                .tripId(tripId)
                .calculationType("POST_TRIP_ESTIMATE")
                .cargoPayloadTons(BigDecimal.valueOf(10))
                .totalDistanceKm(BigDecimal.valueOf(100))
                .emptyRunningDistanceKm(BigDecimal.ZERO)
                .fuelType("DIESEL")
                .euroStandard("EURO_5")
                .build());

    assertEquals("SUPERSEDED", priorAccounting.getCalculationStatus());
    assertEquals(2, actualResp.getVersionNumber());
    // 10t * 100km * 0.080 = 80.0000 kg (NO DAF on GPS_ACTUAL!)
    assertEquals(0, new BigDecimal("80.0000").compareTo(actualResp.getTotalCo2eKg()));

    // 2. UNKNOWN fuel triggers BLOCKED audit record (BRULE-13)
    priorAccounting.setCalculationStatus("CALCULATED");
    when(emissionCalculationRepository.findByTripId(tripId)).thenReturn(List.of(priorAccounting));
    EmissionCalculationResponse blocked =
        accountingService.calculateGlecV3Emissions(
            EmissionCalculationRequest.builder()
                .tripId(tripId)
                .cargoPayloadTons(BigDecimal.valueOf(10))
                .totalDistanceKm(BigDecimal.valueOf(100))
                .emptyRunningDistanceKm(BigDecimal.ZERO)
                .calculationType("POST_TRIP_ESTIMATE")
                .fuelType("UNKNOWN")
                .build());
    assertEquals("BLOCKED", blocked.getCalculationStatus());
    assertNull(blocked.getTotalCo2eKg());
    assertEquals(
        "CALCULATED",
        priorAccounting.getCalculationStatus(),
        "A failed recalculation must preserve the last valid result");
    ArgumentCaptor<EmissionCalculation> saved = ArgumentCaptor.forClass(EmissionCalculation.class);
    verify(emissionCalculationRepository, times(2)).save(saved.capture());
    assertEquals("TIER_2_MODELED", saved.getAllValues().get(0).getDataQualityTier());
    assertNull(
        saved.getAllValues().get(0).getTtwCo2eKg(),
        "Do not invent a TTW split from an unspecified factor");
    assertNull(saved.getAllValues().get(0).getWtwCo2eKg());
  }

  @Test
  void submitPod_recordsDeliveryWithoutClosingTripOrInventingCarbon() {
    var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    PodService podService =
        new PodService(
            proofOfDeliveryRepository,
            podMapper,
            new com.ccadro.carbon.validate.CarbonComplianceValidator(proofOfDeliveryRepository),
            jdbc);

    UUID tripId = UUID.randomUUID();
    UUID shipmentId = UUID.randomUUID();
    PodSubmissionRequest req =
        PodSubmissionRequest.builder()
            .tripId(tripId)
            .shipmentId(shipmentId)
            .recipientName("Nguyen Van A")
            .actualDistanceKm(BigDecimal.valueOf(42.5))
            .cargoPayloadTons(BigDecimal.valueOf(16.8))
            .fuelType("ELECTRIC")
            .euroStandard("ZERO_EMISSION")
            .build();

    when(jdbc.queryForList(anyString(), eq(tripId)))
        .thenReturn(
            List.of(
                java.util.Map.of("shipment_id", shipmentId.toString(), "status", "IN_TRANSIT")));
    when(proofOfDeliveryRepository.findByTripId(tripId)).thenReturn(Optional.empty());
    when(podMapper.toEntity(any()))
        .thenAnswer(
            inv -> {
              PodSubmissionRequest r = inv.getArgument(0);
              ProofOfDelivery entity = new ProofOfDelivery();
              entity.setTripId(r.getTripId());
              entity.setShipmentId(r.getShipmentId());
              entity.setRecipientName(r.getRecipientName());
              entity.setActualDistanceKm(r.getActualDistanceKm());
              return entity;
            });
    when(proofOfDeliveryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(podMapper.toResponse(any())).thenReturn(new PodResponse());

    podService.submitDelivery(req, "dispatcher", "ROLE_DISPATCHER");

    verifyNoInteractions(emissionCalculationRepository, emissionFactorRepository);
    ArgumentCaptor<ProofOfDelivery> evidence = ArgumentCaptor.forClass(ProofOfDelivery.class);
    verify(proofOfDeliveryRepository).save(evidence.capture());
    assertEquals("DELIVERY_DECLARED", evidence.getValue().getDistanceSource());

    // Duplicate ePOD must throw POD_ALREADY_SUBMITTED
    when(proofOfDeliveryRepository.findByTripId(tripId))
        .thenReturn(Optional.of(new ProofOfDelivery()));
    AppException dupEx =
        assertThrows(
            AppException.class,
            () -> podService.submitDelivery(req, "dispatcher", "ROLE_DISPATCHER"));
    assertEquals(ErrorCode.POD_ALREADY_SUBMITTED, dupEx.getErrorCode());
  }
}
