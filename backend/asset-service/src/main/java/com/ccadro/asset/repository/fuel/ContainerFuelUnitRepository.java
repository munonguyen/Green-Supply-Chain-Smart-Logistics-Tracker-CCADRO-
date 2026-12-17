package com.ccadro.asset.repository.fuel;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.fuel.ContainerFuelUnit;

public interface ContainerFuelUnitRepository extends JpaRepository<ContainerFuelUnit, UUID> {
    Optional<ContainerFuelUnit> findByGensetCode(String gensetCode);

    Optional<ContainerFuelUnit> findByRfidTag(String rfidTag);
}
