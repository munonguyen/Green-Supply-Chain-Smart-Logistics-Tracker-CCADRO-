package com.ccadro.asset.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.PreTripInspection;

@Repository
public interface PreTripInspectionRepository extends JpaRepository<PreTripInspection, UUID> {
    Optional<PreTripInspection> findFirstByVehicleIdAndDriverIdAndShipmentIdOrderByInspectionTimeDescCreatedAtDesc(
            UUID vehicleId, UUID driverId, UUID shipmentId);

    Optional<PreTripInspection> findFirstByVehicleIdOrderByInspectionTimeDesc(UUID vehicleId);
}
