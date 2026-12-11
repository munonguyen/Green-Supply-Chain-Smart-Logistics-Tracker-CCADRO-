package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.entity.EmissionFactor;
import com.ccadro.carbon.mapper.CarbonMapper;
import com.ccadro.carbon.repository.EmissionCalculationRepository;
import com.ccadro.carbon.repository.EmissionFactorRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmissionFactorIntegrityTest {
  private final EmissionFactorRepository factors = mock(EmissionFactorRepository.class);
  private final EmissionAccountingService service = new EmissionAccountingService(
      factors, mock(EmissionCalculationRepository.class), mock(CarbonMapper.class),
      new CcadroProperties());

  private EmissionFactor factor(String code) {
    EmissionFactor f = new EmissionFactor();
    f.setFactorCode(code);
    f.setFuelType("DIESEL");
    f.setEuroStandard("EURO_5");
    f.setActive(true);
    return f;
  }

  @Test void missingVehicleMetadataMustNotChooseDefault() {
    assertTrue(service.resolveEmissionFactor(null, null).isEmpty());
    assertTrue(service.resolveEmissionFactor("DIESEL", null).isEmpty());
    assertTrue(service.resolveEmissionFactor(null, "EURO_5").isEmpty());
    verifyNoInteractions(factors);
  }

  @Test void ambiguousFactorsMustNotBeChosenArbitrarily() {
    when(factors.findAll()).thenReturn(List.of(factor("A"), factor("B")));
    assertTrue(service.resolveEmissionFactor("DIESEL", "EURO_5").isEmpty());
  }

  @Test void uniqueActiveFactorIsSelected() {
    EmissionFactor active = factor("A");
    EmissionFactor inactive = factor("B");
    inactive.setActive(false);
    when(factors.findAll()).thenReturn(List.of(active, inactive));
    assertSame(active, service.resolveEmissionFactor("diesel", "euro_5").orElseThrow());
    assertTrue(service.resolveEmissionFactor("ELECTRIC", "ZERO_EMISSION").isEmpty());
  }
}
