package com.ccadro.carbon.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CarbonBenchmarkResponse {
    UUID id;
    String benchmarkName;
    String originZone;
    String destinationZone;
    BigDecimal averageCo2ePerTonneKm;
    BigDecimal bestInClassCo2ePerTonneKm;
    String periodMonth;
    String corridorCode;
    String corridorName;
    BigDecimal benchmarkIntensityGPerTonKm;
    BigDecimal targetReductionPercentage;
}
