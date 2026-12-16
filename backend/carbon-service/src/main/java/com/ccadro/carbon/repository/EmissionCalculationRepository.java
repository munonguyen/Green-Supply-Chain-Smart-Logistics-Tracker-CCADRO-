package com.ccadro.carbon.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.EmissionCalculation;

@Repository
public interface EmissionCalculationRepository extends JpaRepository<EmissionCalculation, UUID> {
    List<EmissionCalculation> findByTripId(UUID tripId);
}
