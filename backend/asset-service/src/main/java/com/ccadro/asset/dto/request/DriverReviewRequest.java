package com.ccadro.asset.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DriverReviewRequest {
    @NotNull(message = "tripId is required")
    java.util.UUID tripId;

    @jakarta.validation.constraints.Size(max = 150)
    String authorName;

    @jakarta.validation.constraints.Size(max = 50)
    String shipmentCode;

    @NotNull(message = "rating is required")
    @Min(value = 1, message = "rating must be at least 1")
    @Max(value = 5, message = "rating must be at most 5")
    Integer rating;

    @jakarta.validation.constraints.Size(max = 2000)
    String comment;
}
