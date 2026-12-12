package com.verdant.shipment;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class ShipmentDtos {
  private ShipmentDtos() {}

  public record Create(
      @NotBlank @Size(max = 200) String origin,
      @NotBlank @Size(max = 200) String destination,
      @NotNull @DecimalMin("0.01") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
          BigDecimal cargoWeightTons) {}

  public record Assign(@NotNull Long vehicleId, @NotNull Long driverId) {}

  public record Deliver(@NotBlank @Size(max = 100) String recipientName) {}

  public record Complete(
      @NotNull @DecimalMin("0.001") @DecimalMax("100000") @Digits(integer = 6, fraction = 3)
          BigDecimal totalDistanceKm,
      @NotNull @PositiveOrZero @Digits(integer = 6, fraction = 3) BigDecimal emptyDistanceKm) {}

  public record View(
      Long id,
      String origin,
      String destination,
      BigDecimal cargoWeightTons,
      ShipmentStatus status,
      String customerName,
      Long driverId,
      String driverName,
      Long vehicleId,
      String plateNumber,
      Instant createdAt,
      Instant startedAt,
      Instant deliveredAt,
      Instant completedAt,
      String recipientName,
      BigDecimal totalDistanceKm,
      BigDecimal emptyDistanceKm) {}

  public record DriverView(Long id, String displayName, boolean available) {}
}
