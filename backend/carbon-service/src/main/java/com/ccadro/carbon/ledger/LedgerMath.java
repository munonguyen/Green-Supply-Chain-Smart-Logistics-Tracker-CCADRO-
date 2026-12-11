package com.ccadro.carbon.ledger;

import java.math.*;
import java.time.*;
import java.util.*;

/** Reconciled energy is counted once. Legs describe scope/allocation, never extra emissions. */
public final class LedgerMath {
  public static final String METHOD = "RECONCILED_ENERGY_V1",
      ALLOCATION = "SINGLE_SHIPMENT_WHOLE_INTERVAL_V1";

  private LedgerMath() {}

  public record Amounts(
      BigDecimal ttwCo2Kg, BigDecimal ttwCo2eKg, BigDecimal wttCo2eKg, BigDecimal wtwCo2eKg) {}

  public static Amounts component(BigDecimal amount, LedgerDtos.Factor factor) {
    require(amount != null && amount.signum() >= 0, "Invalid consumed energy");
    var co2 = multiply(amount, factor.ttwCo2KgPerUnit());
    var ttw = multiply(amount, factor.ttwCo2eKgPerUnit());
    var wtt = multiply(amount, factor.wttCo2eKgPerUnit());
    return new Amounts(co2, ttw, wtt, ttw == null || wtt == null ? null : ttw.add(wtt));
  }

  private static BigDecimal multiply(BigDecimal amount, BigDecimal factor) {
    require(factor == null || factor.signum() >= 0, "Negative emission factor");
    return factor == null ? null : amount.multiply(factor).setScale(8, RoundingMode.HALF_UP);
  }

  public static Amounts sum(List<Amounts> components) {
    require(!components.isEmpty(), "No energy components");
    BigDecimal co2 = BigDecimal.ZERO, ttw = BigDecimal.ZERO, wtt = BigDecimal.ZERO;
    for (var c : components) {
      co2 = co2 == null || c.ttwCo2Kg() == null ? null : co2.add(c.ttwCo2Kg());
      ttw = ttw == null || c.ttwCo2eKg() == null ? null : ttw.add(c.ttwCo2eKg());
      wtt = wtt == null || c.wttCo2eKg() == null ? null : wtt.add(c.wttCo2eKg());
    }
    return new Amounts(co2, ttw, wtt, ttw == null || wtt == null ? null : ttw.add(wtt));
  }

  public static BigDecimal validateLegs(LedgerDtos.Operations operations, BigDecimal gpsKm) {
    require(
        ALLOCATION.equals(operations.allocationPolicy()),
        "Only the declared single-shipment interval policy is supported");
    require(
        operations.from() != null
            && operations.to() != null
            && operations.to().isAfter(operations.from()),
        "Invalid operation interval");
    require(
        operations.legs() != null && !operations.legs().isEmpty(),
        "Explicit loaded/empty/idle legs are required");
    Instant cursor = operations.from();
    BigDecimal distance = BigDecimal.ZERO, empty = BigDecimal.ZERO;
    for (var leg : operations.legs()) {
      require(
          leg.from() != null
              && leg.to() != null
              && cursor.equals(leg.from())
              && leg.to().isAfter(leg.from()),
          "Legs must cover the interval in order without gaps or overlaps");
      require(
          leg.distanceKm() != null
              && leg.distanceKm().signum() >= 0
              && leg.payloadTons() != null
              && leg.payloadTons().signum() >= 0,
          "Invalid distance/load");
      require(
          Set.of("LOADED", "EMPTY", "IDLE", "PTO").contains(leg.kind()),
          "Unsupported operation kind");
      if ("LOADED".equals(leg.kind()))
        require(leg.payloadTons().signum() > 0, "Loaded leg requires payload");
      if ("EMPTY".equals(leg.kind())) {
        require(leg.payloadTons().signum() == 0, "Empty leg cannot contain cargo");
        empty = empty.add(leg.distanceKm());
      }
      if (Set.of("IDLE", "PTO").contains(leg.kind()))
        require(leg.distanceKm().signum() == 0, "Stationary activity cannot add distance");
      distance = distance.add(leg.distanceKm());
      cursor = leg.to();
    }
    require(cursor.equals(operations.to()), "Missing end of operation interval");
    require(
        gpsKm != null
            && gpsKm.signum() > 0
            && distance
                    .subtract(gpsKm)
                    .abs()
                    .compareTo(gpsKm.multiply(new BigDecimal("0.05")).max(new BigDecimal("0.100")))
                <= 0,
        "Leg distance must reconcile with Tracking GPS within 5% or 100 metres");
    return empty;
  }

  public static void require(boolean valid, String message) {
    if (!valid) throw new IllegalArgumentException(message);
  }
}
