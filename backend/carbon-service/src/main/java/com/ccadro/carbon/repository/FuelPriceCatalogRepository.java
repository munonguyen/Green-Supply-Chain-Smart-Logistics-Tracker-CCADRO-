package com.ccadro.carbon.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.FuelPriceCatalog;

@Repository
public interface FuelPriceCatalogRepository extends JpaRepository<FuelPriceCatalog, UUID> {
    Optional<FuelPriceCatalog> findByFuelType(String fuelType);

    List<FuelPriceCatalog> findAllByIsActiveTrue();
}
