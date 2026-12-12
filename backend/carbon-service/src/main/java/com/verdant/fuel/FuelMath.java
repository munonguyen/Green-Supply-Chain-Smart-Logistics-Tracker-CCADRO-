package com.verdant.fuel;

import java.math.*;

/** Diesel reference only. CO2 from combustion is not lifecycle CO2e or measured exhaust. */
public final class FuelMath {
  public static final String SCOPE = "TTW_CO2_REFERENCE";
  public static final String VERSION = "EPA_2025_TABLE_2_DIESEL";
  public static final String SOURCE =
      "https://www.epa.gov/system/files/documents/2025-01/ghg-emission-factors-hub-2025.pdf";
  // 10.21 kg CO2 / US gallon; one US gallon = 3.785411784 litres.
  public static final BigDecimal KG_PER_LITER =
      new BigDecimal("10.21").divide(new BigDecimal("3.785411784"), 10, RoundingMode.HALF_UP);

  private FuelMath() {}

  public static BigDecimal consumed(
      BigDecimal opening, BigDecimal refill, BigDecimal closing, BigDecimal removed) {
    for (var n : new BigDecimal[] {opening, refill, closing, removed})
      if (n == null || n.signum() < 0)
        throw new IllegalArgumentException("Cần đủ bốn lượng nhiên liệu không âm");
    var total = opening.add(refill).subtract(closing).subtract(removed);
    if (total.signum() <= 0)
      throw new IllegalArgumentException(
          "Cân bằng nhiên liệu phải dương cho chuyến xe diesel đã chạy");
    return total;
  }

  public static BigDecimal co2(BigDecimal liters) {
    return liters.multiply(KG_PER_LITER).setScale(3, RoundingMode.HALF_UP);
  }
}
