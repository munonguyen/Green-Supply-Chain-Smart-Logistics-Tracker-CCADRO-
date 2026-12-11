package com.ccadro.carbon.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmissionCalculationRequest {

  @NotNull(message = "tripId must not be null")
  UUID tripId;

  @NotBlank(message = "calculationType must not be blank")
  String calculationType; // PLANNING, POST_TRIP_ESTIMATE, POST_TRIP_ACCOUNTING

  @DecimalMin(value = "0.01")
  BigDecimal cargoPayloadTons;

  @DecimalMin(value = "0.01")
  BigDecimal totalDistanceKm;

  @jakarta.validation.constraints.PositiveOrZero BigDecimal emptyRunningDistanceKm;
  String distanceSource;
  String fuelType;
  String euroStandard;
}
