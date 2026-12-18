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
public class DriverReviewResponse {
    UUID id;
    UUID driverId;
    UUID tripId;
    String authorName;
    String shipmentCode;
    Integer rating;
    String comment;
    Instant createdAt;
    String handlingStatus;
    String resolution;
    java.math.BigDecimal driverRating;
}
