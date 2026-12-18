package com.ccadro.asset.repository.fuel;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.fuel.FuelStation;

public interface FuelStationRepository extends JpaRepository<FuelStation, UUID> {
    Optional<FuelStation> findByStationCode(String stationCode);
}
