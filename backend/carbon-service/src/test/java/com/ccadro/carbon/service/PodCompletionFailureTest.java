package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.entity.ProofOfDelivery;
import com.ccadro.carbon.mapper.PodMapper;
import com.ccadro.carbon.repository.ProofOfDeliveryRepository;
import com.ccadro.carbon.validate.CarbonComplianceValidator;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PodCompletionFailureTest {
  @Test
  void unavailableTrackingCannotProduceASuccessfulPodOrCarbonEntry() {
    var repository = mock(ProofOfDeliveryRepository.class);
    var mapper = mock(PodMapper.class);
    var accounting = mock(EmissionAccountingService.class);
    var completion = mock(TripCompletion.class);
    var service =
        new PodService(
            repository, mapper, accounting, new CarbonComplianceValidator(repository), completion);
    var request =
        PodSubmissionRequest.builder()
            .tripId(UUID.randomUUID())
            .shipmentId(UUID.randomUUID())
            .actualDistanceKm(BigDecimal.TEN)
            .cargoPayloadTons(BigDecimal.TEN)
            .fuelType("DIESEL")
            .euroStandard("EURO_5")
            .build();
    var pod = new ProofOfDelivery();
    pod.setActualDistanceKm(BigDecimal.TEN);
    when(mapper.toEntity(request)).thenReturn(pod);
    doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY))
        .when(completion)
        .complete(request.getTripId());
    assertThrows(
        ResponseStatusException.class, () -> service.submitPodAndCalculateEmissions(request));
    verify(repository, never()).save(any());
    verifyNoInteractions(accounting);
  }
}
