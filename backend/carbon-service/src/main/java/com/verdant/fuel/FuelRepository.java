package com.verdant.fuel;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface FuelRepository extends JpaRepository<FuelEntry, Long> {
  Optional<FuelEntry> findFirstByShipmentIdOrderByRevisionDesc(Long shipmentId);

  List<FuelEntry> findByShipmentIdOrderByRevisionDesc(Long shipmentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select f from FuelEntry f where f.id=:id")
  Optional<FuelEntry> lockById(Long id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<FuelEntry> findTopByShipmentIdOrderByRevisionDesc(Long shipmentId);

  @Query("select coalesce(max(f.revision),0) from FuelEntry f where f.shipmentId=:shipmentId")
  int maxRevision(Long shipmentId);

  @Query(
      "select f from FuelEntry f where f.status=:status and f.revision=(select max(e.revision) from"
          + " FuelEntry e where e.shipmentId=f.shipmentId) order by f.shipmentId desc")
  List<FuelEntry> findCurrentByStatus(FuelStatus status);
}
