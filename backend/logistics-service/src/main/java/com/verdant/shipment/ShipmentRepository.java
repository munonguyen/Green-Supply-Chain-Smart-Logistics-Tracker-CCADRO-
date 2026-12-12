package com.verdant.shipment;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
  @Query(
      "select s from Shipment s where (:customerId is null or s.customerId=:customerId) and"
          + " (:driverId is null or s.driverId=:driverId) and (:status is null or"
          + " s.status=:status)")
  Page<Shipment> findVisible(
      Long customerId, Long driverId, ShipmentStatus status, Pageable pageable);

  boolean existsByVehicleIdAndStatusIn(Long vehicleId, Collection<ShipmentStatus> statuses);

  boolean existsByDriverIdAndStatusIn(Long driverId, Collection<ShipmentStatus> statuses);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Shipment s where s.id=:id")
  Optional<Shipment> lockById(Long id);
}
