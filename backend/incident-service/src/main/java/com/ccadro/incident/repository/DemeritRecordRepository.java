package com.ccadro.incident.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.incident.entity.DemeritRecord;

@Repository
public interface DemeritRecordRepository extends JpaRepository<DemeritRecord, UUID> {
    List<DemeritRecord> findByDriverId(UUID driverId);
}
