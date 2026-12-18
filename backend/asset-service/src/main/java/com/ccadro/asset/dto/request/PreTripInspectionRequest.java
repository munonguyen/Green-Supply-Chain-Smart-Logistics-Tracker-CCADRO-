package com.ccadro.asset.dto.request;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAlias;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PreTripInspectionRequest {
    UUID vehicleId;
    UUID driverId;
    UUID shipmentId;
    Boolean tirePressurePassed;
    Boolean brakeSystemPassed;
    Boolean lightingSystemPassed;

    @JsonAlias({"fluidLevelsPassed", "fluidLevelPassed"})
    Boolean fluidLevelPassed;

    Boolean cargoSecuringPassed;
    Boolean emergencyKitPassed;
    String remarks;
}
