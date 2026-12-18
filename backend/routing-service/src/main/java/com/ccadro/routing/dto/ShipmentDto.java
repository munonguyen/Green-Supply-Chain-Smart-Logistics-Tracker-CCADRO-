package com.ccadro.routing.dto;

import java.math.BigDecimal;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShipmentDto {
    UUID id;
    UUID assignedVehicleId;
    String shipmentCode;
    String customerId;
    String originName;
    String originAddress;
    Double originLatitude;
    Double originLongitude;
    String destinationName;
    String destinationAddress;
    Double destinationLatitude;
    Double destinationLongitude;
    BigDecimal cargoWeightTons;
    String status;
    java.time.Instant pickupTimePlanned;
}
