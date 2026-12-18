package com.ccadro.asset.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.ThirdPartyHandover;

@Repository
public interface ThirdPartyHandoverRepository extends JpaRepository<ThirdPartyHandover, UUID> {
    Optional<ThirdPartyHandover> findByContainerCode(String containerCode);

    List<ThirdPartyHandover> findAllByOrderByUpdatedAtDesc();
}
