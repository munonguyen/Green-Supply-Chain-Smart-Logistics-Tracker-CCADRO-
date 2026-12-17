package com.ccadro.asset.repository.fuel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.fuel.FuelStationNozzle;

public interface FuelStationNozzleRepository extends JpaRepository<FuelStationNozzle, UUID> {
    List<FuelStationNozzle> findByStationIdOrderByNozzleCodeAsc(UUID stationId);

    Optional<FuelStationNozzle> findByStationIdAndNozzleCode(UUID stationId, String nozzleCode);
}
