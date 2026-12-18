package com.ccadro.asset.dto.response;

import java.time.LocalDate;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VehicleMaintenanceResponse {
    UUID id;
    UUID vehicleId;
    String maintenanceType;
    String status;
    LocalDate scheduledDate;
    LocalDate completedDate;
}
