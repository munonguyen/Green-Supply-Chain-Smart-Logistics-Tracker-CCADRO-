package com.ccadro.carbon.ledger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/** Explicit units, gas coverage and measurement boundaries; no catalogue defaults. */
public final class LedgerDtos {
  private LedgerDtos() {}

  public record Factor(
      @NotBlank @Size(max = 100) String code,
      @NotBlank @Size(max = 100) String version,
      @NotBlank String fuelType,
      @NotBlank String unit,
      @NotBlank String energyBoundary,
      @NotBlank @Pattern(regexp = "[A-Z]{2}") String country,
      @Min(2000) @Max(2200) int activityYear,
      @NotBlank String fuelBlend,
      @NotNull Instant validFrom,
      @NotNull Instant validTo,
      @PositiveOrZero BigDecimal ttwCo2KgPerUnit,
      @PositiveOrZero BigDecimal ttwCo2eKgPerUnit,
      @PositiveOrZero BigDecimal wttCo2eKgPerUnit,
      @Size(max = 200) String gwpBasis,
      @NotBlank @Size(max = 2000) String sourceReference,
      @NotBlank @Pattern(regexp = "[a-fA-F0-9]{64}") String sourceSha256,
      @NotBlank @Size(min = 10, max = 2000) String applicabilityEvidence) {}

  public record Leg(
      @NotBlank String kind,
      @NotNull Instant from,
      @NotNull Instant to,
      @NotNull @PositiveOrZero BigDecimal distanceKm,
      @NotNull @PositiveOrZero BigDecimal payloadTons,
      @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}

  public record Operations(
      @NotNull Instant from,
      @NotNull Instant to,
      @NotEmpty @Size(max = 10000) List<@NotNull @Valid Leg> legs,
      @NotBlank String allocationPolicy,
      @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}

  public record Electricity(
      @NotNull Instant from,
      @NotNull Instant to,
      @NotNull @PositiveOrZero BigDecimal counterStartKwh,
      @NotNull @PositiveOrZero BigDecimal counterEndKwh,
      @NotBlank String meterId,
      @NotBlank @Size(min = 10, max = 2000) String calibrationReference,
      @NotNull Instant calibrationValidFrom,
      @NotNull Instant calibrationValidTo,
      @NotBlank @Size(min = 10, max = 2000) String evidenceReference,
      @NotBlank @Pattern(regexp = "[a-fA-F0-9]{64}") String rawDataSha256) {}

  public record Review(
      boolean approve, @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}

  public record Publish(
      @NotNull UUID operationsId,
      UUID fuelObservationId,
      UUID electricityObservationId,
      @NotNull UUID mainFactorId,
      UUID auxiliaryFactorId,
      @NotBlank String auxiliaryCoverage,
      String auxiliaryFuelType,
      String auxiliaryFuelBlend,
      @NotBlank @Size(min = 10, max = 2000) String scopeEvidenceReference,
      @NotBlank @Pattern(regexp = "[A-Z]{2}") String country,
      @NotBlank String fuelBlend,
      @NotNull @PositiveOrZero Long expectedVersion) {}
}
