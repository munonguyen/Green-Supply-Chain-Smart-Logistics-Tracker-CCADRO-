package com.ccadro.energy;

import java.math.*;

/** CO2 from combustion, not lifecycle CO2e or direct exhaust measurement. */
public final class FuelFactors {
  public static final String SOURCE =
      "https://www.epa.gov/system/files/documents/2025-01/ghg-emission-factors-hub-2025.pdf";
  public static final String VERSION = "EPA_2025_TABLE_2_TTW_CO2";

  private FuelFactors() {}

  public static double ttwCo2KgPerLiter(String fuel) {
    String perGallon =
        switch (fuel) {
          case "DIESEL" -> "10.21";
          case "GASOLINE" -> "8.78";
          default ->
              throw new IllegalArgumentException(
                  "Chưa có hệ số TTW CO₂ đã khai báo cho nhiên liệu này");
        };
    return new BigDecimal(perGallon)
        .divide(new BigDecimal("3.785411784"), 10, RoundingMode.HALF_UP)
        .doubleValue();
  }
}
