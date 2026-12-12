package com.verdant;

import static org.junit.jupiter.api.Assertions.*;

import com.verdant.fuel.FuelMath;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FuelMathTest {
  private BigDecimal n(String value) {
    return new BigDecimal(value);
  }

  @Test
  void purchaseVolumeIsNotConsumedVolume() {
    assertEquals(0, n("100").compareTo(FuelMath.consumed(n("200"), n("50"), n("140"), n("10"))));
  }

  @Test
  void impossibleOrIncompleteBalanceIsRejected() {
    assertThrows(
        IllegalArgumentException.class, () -> FuelMath.consumed(n("10"), n("0"), n("20"), n("0")));
    assertThrows(
        IllegalArgumentException.class, () -> FuelMath.consumed(n("10"), null, n("0"), n("0")));
  }

  @Test
  void referenceFactorConvertsUsGallonsAndReportsOnlyCo2() {
    assertEquals("269.720", FuelMath.co2(n("100")).toPlainString());
    assertEquals("TTW_CO2_REFERENCE", FuelMath.SCOPE);
  }
}
