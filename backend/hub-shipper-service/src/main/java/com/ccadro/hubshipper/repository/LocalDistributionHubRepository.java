package com.ccadro.hubshipper.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.LocalDistributionHub;

@Repository
public interface LocalDistributionHubRepository extends JpaRepository<LocalDistributionHub, UUID> {
    Optional<LocalDistributionHub> findByHubCode(String hubCode);

    List<LocalDistributionHub> findAllByOrderByHubCodeAsc();
}
