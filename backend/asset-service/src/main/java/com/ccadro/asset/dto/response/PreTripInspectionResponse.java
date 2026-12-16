package com.ccadro.asset.dto.response;

import java.time.Instant;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PreTripInspectionResponse {
    UUID id;
    UUID vehicleId;
    UUID driverId;
    Boolean isPassed;
    String remarks;
    Instant inspectedAt;
}
