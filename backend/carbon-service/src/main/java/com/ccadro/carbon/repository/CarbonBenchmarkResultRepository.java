package com.ccadro.carbon.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.CarbonBenchmarkResult;

@Repository
public interface CarbonBenchmarkResultRepository extends JpaRepository<CarbonBenchmarkResult, UUID> {
    List<CarbonBenchmarkResult> findByTripId(UUID tripId);
}
