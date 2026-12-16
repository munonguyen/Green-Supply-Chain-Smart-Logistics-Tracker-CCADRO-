package com.ccadro.asset.fuel;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ContainerFuelUnitRepository extends JpaRepository<ContainerFuelUnit, UUID> {
    Optional<ContainerFuelUnit> findByGensetCode(String gensetCode);

    Optional<ContainerFuelUnit> findByRfidTag(String rfidTag);
}
