package com.verdant.shipment;

import java.util.List;

public enum ShipmentStatus {
  NEW,
  ASSIGNED,
  IN_TRANSIT,
  DELIVERED,
  COMPLETED,
  CANCELLED;
  // A delivered order still reserves its truck until the return/empty leg is finished.
  public static final List<ShipmentStatus> OPEN = List.of(ASSIGNED, IN_TRANSIT, DELIVERED);
}
