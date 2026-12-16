package com.ccadro.carbon.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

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
    String calculationType; // PLANNING or POST_TRIP

    @DecimalMin(value = "0.01")
    BigDecimal cargoPayloadTons;

    @DecimalMin(value = "0.01")
    BigDecimal totalDistanceKm;

    @jakarta.validation.constraints.PositiveOrZero
    BigDecimal emptyRunningDistanceKm;

    String distanceSource;
    String fuelType;
    String euroStandard;

    @jakarta.validation.constraints.Positive
    @jakarta.validation.constraints.DecimalMax("100000")
    @jakarta.validation.constraints.Digits(integer = 6, fraction = 3)
    BigDecimal fuelConsumedLiters;

    @jakarta.validation.constraints.Size(max = 500)
    String fuelEvidenceReference;
}
