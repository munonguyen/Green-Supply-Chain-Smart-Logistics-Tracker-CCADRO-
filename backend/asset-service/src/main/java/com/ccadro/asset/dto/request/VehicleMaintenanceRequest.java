package com.ccadro.asset.dto.request;

import java.time.LocalDate;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VehicleMaintenanceRequest {
    UUID vehicleId;
    String maintenanceType;
    String description;
    LocalDate scheduledDate;
}
