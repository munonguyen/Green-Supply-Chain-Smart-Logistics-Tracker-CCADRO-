package com.ccadro.tracking.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.*;

public record CompleteTripRequest(
        @NotNull @Positive @DecimalMax("1000000") @Digits(integer = 7, fraction = 3) BigDecimal totalDistanceKm,
        @NotNull @PositiveOrZero @DecimalMax("1000000") @Digits(integer = 7, fraction = 3)
                BigDecimal emptyRunningDistanceKm) {}
