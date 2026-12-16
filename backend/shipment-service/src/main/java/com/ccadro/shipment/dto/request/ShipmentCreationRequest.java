package com.ccadro.shipment.dto.request;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShipmentCreationRequest {

    @NotBlank(message = "shipmentCode must not be blank")
    @Size(max = 50)
    String shipmentCode;

    @NotBlank(message = "customerId must not be blank")
    @Size(max = 50)
    String customerId;

    @NotBlank(message = "originName must not be blank")
    @Size(max = 200)
    String originName;

    String originAddress;

    @NotNull(message = "originLatitude must not be null")
    @DecimalMin("-90")
    @DecimalMax("90")
    Double originLatitude;

    @NotNull(message = "originLongitude must not be null")
    @DecimalMin("-180")
    @DecimalMax("180")
    Double originLongitude;

    @NotBlank(message = "destinationName must not be blank")
    @Size(max = 200)
    String destinationName;

    String destinationAddress;

    @NotNull(message = "destinationLatitude must not be null")
    @DecimalMin("-90")
    @DecimalMax("90")
    Double destinationLatitude;

    @NotNull(message = "destinationLongitude must not be null")
    @DecimalMin("-180")
    @DecimalMax("180")
    Double destinationLongitude;

    @NotNull(message = "cargoWeightTons must not be null")
    @DecimalMin(value = "0.01", message = "cargoWeightTons must be greater than 0")
    @Digits(integer = 8, fraction = 2)
    BigDecimal cargoWeightTons;

    @DecimalMin("0")
    @Digits(integer = 8, fraction = 2)
    BigDecimal cargoVolumeM3;

    @Size(max = 200)
    String cargoType;

    Boolean isHazardous;
    Instant pickupTimePlanned;
    Instant deliveryDeadline;

    @Size(max = 2000)
    String notes;

    @Size(max = 30)
    String requestedPowertrain;

    @Size(max = 30)
    String containerTypeRequired;

    String distance;
    BigDecimal distanceKm;
    String distanceUnit;
}
