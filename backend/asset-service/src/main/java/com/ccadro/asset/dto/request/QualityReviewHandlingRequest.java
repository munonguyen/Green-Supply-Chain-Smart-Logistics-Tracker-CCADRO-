package com.ccadro.asset.dto.request;

import jakarta.validation.constraints.*;

public record QualityReviewHandlingRequest(
        @NotBlank @Pattern(regexp = "IN_PROGRESS|RESOLVED") String status,
        @NotBlank @Size(max = 2000) String correctiveAction,
        @Size(max = 2000) String resolution,
        @NotNull @PositiveOrZero Long version) {}
