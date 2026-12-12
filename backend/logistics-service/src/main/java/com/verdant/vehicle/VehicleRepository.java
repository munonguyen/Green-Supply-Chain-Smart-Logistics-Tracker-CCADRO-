package com.verdant.vehicle;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
  List<Vehicle> findAllByOrderByPlateNumber();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select v from Vehicle v where v.id=:id")
  Optional<Vehicle> lockById(Long id);
}
