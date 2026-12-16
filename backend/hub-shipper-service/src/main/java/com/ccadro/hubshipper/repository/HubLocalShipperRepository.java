package com.ccadro.hubshipper.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.HubLocalShipper;

@Repository
public interface HubLocalShipperRepository extends JpaRepository<HubLocalShipper, UUID> {
    List<HubLocalShipper> findByHubCodeOrderByShipperCodeAsc(String hubCode);

    Optional<HubLocalShipper> findFirstByHubCodeOrderByShipperCodeAsc(String hubCode);

    Optional<HubLocalShipper> findByShipperCode(String shipperCode);

    Optional<HubLocalShipper> findFirstByAccountUsernameIgnoreCase(String accountUsername);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from HubLocalShipper s where s.shipperCode=:code")
    Optional<HubLocalShipper> findForAssignment(@org.springframework.data.repository.query.Param("code") String code);
}
