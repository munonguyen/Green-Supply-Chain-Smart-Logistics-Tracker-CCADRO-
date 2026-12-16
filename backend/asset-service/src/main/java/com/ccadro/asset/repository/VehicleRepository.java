package com.ccadro.asset.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.Vehicle;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    @org.springframework.data.jpa.repository.Query(
            value = "SELECT * FROM vehicle WHERE id = :id FOR UPDATE",
            nativeQuery = true)
    Optional<Vehicle> findForAssignment(@org.springframework.data.repository.query.Param("id") UUID id);

    Optional<Vehicle> findByVehicleCode(String vehicleCode);

    Optional<Vehicle> findByPlateNumber(String plateNumber);
}
