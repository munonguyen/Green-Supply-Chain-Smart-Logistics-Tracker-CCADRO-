package com.ccadro.hubshipper.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.HubTaskRangeAssignment;

@Repository
public interface HubTaskRangeAssignmentRepository extends JpaRepository<HubTaskRangeAssignment, UUID> {
    List<HubTaskRangeAssignment> findByHubCodeOrderByAssignedAtDesc(String hubCode);

    List<HubTaskRangeAssignment> findByShipperCodeOrderByAssignedAtDesc(String shipperCode);
}
