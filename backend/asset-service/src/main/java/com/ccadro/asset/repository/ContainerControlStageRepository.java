package com.ccadro.asset.repository;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.entity.ContainerControlStage;

public interface ContainerControlStageRepository extends JpaRepository<ContainerControlStage, UUID> {
    List<ContainerControlStage> findByRoundIdOrderByCompletedAtAsc(UUID roundId);

    boolean existsByRoundIdAndStage(UUID roundId, String stage);
}
