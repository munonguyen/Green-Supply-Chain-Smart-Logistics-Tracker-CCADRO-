package com.verdant.shared;

import java.math.BigDecimal;
import java.time.Instant;

/** Small HTTP DTOs only; no shared JPA entities or cross-database joins. */
public final class Contracts {
  private Contracts() {}

  public record Account(Long id, String username, String displayName, Role role) {}

  public record Shipment(
      Long id,
      Long customerId,
      String customerName,
      Long driverId,
      String driverName,
      String origin,
      String destination,
      String plateNumber,
      String status,
      BigDecimal totalDistanceKm,
      BigDecimal emptyDistanceKm,
      Instant completedAt) {}
}
