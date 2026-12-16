package com.ccadro.asset.fuel;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FuelStationRepository extends JpaRepository<FuelStation, UUID> {
    Optional<FuelStation> findByStationCode(String stationCode);
}
