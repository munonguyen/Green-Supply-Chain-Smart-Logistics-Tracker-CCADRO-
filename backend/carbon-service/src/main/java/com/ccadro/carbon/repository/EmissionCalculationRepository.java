package com.ccadro.carbon.repository;

import com.ccadro.carbon.entity.EmissionCalculation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface EmissionCalculationRepository extends JpaRepository<EmissionCalculation, UUID> {
    @org.springframework.data.jpa.repository.Query(value="SELECT id FROM trip WHERE id=:trip FOR UPDATE", nativeQuery=true)
    List<String> lockTripForAccounting(@org.springframework.data.repository.query.Param("trip") UUID trip);
    List<EmissionCalculation> findByTripId(UUID tripId);
}
