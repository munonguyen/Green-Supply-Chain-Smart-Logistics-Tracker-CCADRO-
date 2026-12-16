package com.ccadro.carbon.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PodSubmissionRequest {
    @NotNull(message = "tripId must not be null")
    UUID tripId;

    @NotNull(message = "shipmentId must not be null")
    UUID shipmentId;

    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(max = 100)
    String recipientName;

    String recipientPhone;
    String signatureUrl;
    String photoEvidenceUrl;

    @jakarta.validation.constraints.Positive
    @jakarta.validation.constraints.Digits(integer = 8, fraction = 3)
    BigDecimal actualDistanceKm;

    BigDecimal cargoPayloadTons;
    String fuelType;
    String euroStandard;
}
