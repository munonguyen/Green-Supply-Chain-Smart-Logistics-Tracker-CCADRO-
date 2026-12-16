package com.ccadro.asset.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.DriverDispatchMessage;

@Repository
public interface DriverDispatchMessageRepository extends JpaRepository<DriverDispatchMessage, UUID> {
    List<DriverDispatchMessage> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<DriverDispatchMessage> findByDriverIdOrderByCreatedAtAsc(UUID driverId);
}
