package com.ccadro.tracking.controller.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class IngestTelemetryRequest {

    @NotNull(message = "Trip ID is required")
    private UUID tripId;

    private UUID externalEventId;
    private UUID routeVersionId;

    @NotNull(message = "Vehicle ID is required")
    private UUID vehicleId;

    @NotNull(message = "Timestamp is required")
    private Instant timestamp;

    @NotNull(message = "Longitude is required")
    private Double longitude;

    @NotNull(message = "Latitude is required")
    private Double latitude;

    private BigDecimal speedKmh;
    private BigDecimal headingDegrees;
    private String rawPayload;
}
