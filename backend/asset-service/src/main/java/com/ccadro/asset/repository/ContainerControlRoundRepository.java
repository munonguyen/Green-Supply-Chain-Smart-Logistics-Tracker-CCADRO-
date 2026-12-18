package com.ccadro.asset.repository;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.entity.ContainerControlRound;

public interface ContainerControlRoundRepository extends JpaRepository<ContainerControlRound, UUID> {
    Optional<ContainerControlRound> findFirstByContainerCodeOrderByRoundNumberDesc(String containerCode);

    List<ContainerControlRound> findByContainerCodeOrderByRoundNumberDesc(String containerCode);
}
