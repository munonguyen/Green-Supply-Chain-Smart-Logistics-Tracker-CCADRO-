package com.ccadro.incident.dto.response;

import java.time.Instant;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FieldIncidentResponse {
    UUID id;
    String incidentCode;
    UUID tripId;
    UUID driverId;
    String incidentType;
    String severity;
    Double latitude;
    Double longitude;
    String description;
    String status;
    Boolean isDeleted;
    Instant deletedAt;
    String deletedBy;
    Instant reportedAt;
}
