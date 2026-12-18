package com.ccadro.routing.entity;

import java.math.BigDecimal;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RouteRequest {
    private UUID shipmentId;
    private Location origin;
    private Location destination;
    private BigDecimal cargoWeightTons;
    private String vehicleFuelType;
    private String euroStandard;
    private java.time.Instant departureTime;

    private UUID vehicleId;
    private com.ccadro.energy.EnergyModel.Profile energyProfile;
    private String energyProfileId;
    private String energyModelKey;
    private Double energyCorrectionFactor;
    private String energyValidationStatus;
    private String objective = "BALANCED";

    public RouteRequest(
            UUID shipmentId,
            Location origin,
            Location destination,
            BigDecimal cargoWeightTons,
            String vehicleFuelType,
            String euroStandard,
            java.time.Instant departureTime) {
        this.shipmentId = shipmentId;
        this.origin = origin;
        this.destination = destination;
        this.cargoWeightTons = cargoWeightTons;
        this.vehicleFuelType = vehicleFuelType;
        this.euroStandard = euroStandard;
        this.departureTime = departureTime;
    }

    public RouteRequest(
            UUID shipmentId,
            Location origin,
            Location destination,
            BigDecimal cargoWeightTons,
            String vehicleFuelType,
            String euroStandard) {
        this(shipmentId, origin, destination, cargoWeightTons, vehicleFuelType, euroStandard, java.time.Instant.now());
    }
}
