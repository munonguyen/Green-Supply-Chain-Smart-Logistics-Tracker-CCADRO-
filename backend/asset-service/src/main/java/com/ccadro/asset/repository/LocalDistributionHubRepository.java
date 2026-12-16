package com.ccadro.asset.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.LocalDistributionHub;

@Repository
public interface LocalDistributionHubRepository extends JpaRepository<LocalDistributionHub, UUID> {
    List<LocalDistributionHub> findAllByOrderByHubCodeAsc();

    Optional<LocalDistributionHub> findByHubCode(String hubCode);
}
