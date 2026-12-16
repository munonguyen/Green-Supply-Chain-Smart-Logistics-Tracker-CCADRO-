package com.ccadro.shipment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShipmentResponse {

    UUID id;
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
    BigDecimal cargoVolumeM3;
    String cargoType;
    String notes;
    String requestedPowertrain;
    String containerTypeRequired;
    Boolean isHazardous;
    Instant pickupTimePlanned;
    Instant deliveryDeadline;
    String status;
    UUID assignedVehicleId;
    UUID assignedDriverId;
    String distance;
    BigDecimal distanceKm;
    String distanceUnit;
    Boolean isDeleted;
    Instant deletedAt;
    String deletedBy;
    Instant createdAt;
    Instant updatedAt;
}
