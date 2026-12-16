package com.ccadro.carbon.energy;

import java.time.Instant;
import java.util.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.ccadro.energy.EnergyModel;
import com.ccadro.energy.EnergyModel.Segment;

public final class EnergyDtos {
    private EnergyDtos() {}

    public record SaveProfile(
            @NotNull @Valid EnergyModel.Profile parameters,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference,
            @NotNull Long expectedRevision) {}

    public record Estimate(
            @NotNull UUID profileId,
            @PositiveOrZero double payloadKg,
            @NotEmpty @Size(max = 10000) List<@NotNull Segment> segments) {}

    public record Observation(
            @NotNull UUID tripId,
            @NotNull UUID profileId,
            @NotNull Instant measuredFrom,
            @NotNull Instant measuredTo,
            @NotBlank String method,
            @NotNull @PositiveOrZero Double counterOrTankStart,
            @NotNull @PositiveOrZero Double counterOrTankEnd,
            @PositiveOrZero double refueledLiters,
            @PositiveOrZero double removedLiters,
            @PositiveOrZero Double actualPayloadKg,
            @Size(max = 2000) String payloadEvidenceReference,
            @PositiveOrZero Double auxiliaryCounterStart,
            @PositiveOrZero Double auxiliaryCounterEnd,
            @NotEmpty @Size(max = 10000) List<@NotNull Segment> segments,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}

    public record Review(boolean approve, @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}
}
