package com.ccadro.hubshipper.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.HubShipperPolicy;

@Repository
public interface HubShipperPolicyRepository extends JpaRepository<HubShipperPolicy, UUID> {
    Optional<HubShipperPolicy> findByHubCode(String hubCode);
}
