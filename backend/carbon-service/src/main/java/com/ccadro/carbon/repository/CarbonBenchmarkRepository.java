package com.ccadro.carbon.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.carbon.entity.CarbonBenchmark;

@Repository
public interface CarbonBenchmarkRepository extends JpaRepository<CarbonBenchmark, UUID> {
    List<CarbonBenchmark> findByOriginZoneAndDestinationZone(String originZone, String destinationZone);
}
