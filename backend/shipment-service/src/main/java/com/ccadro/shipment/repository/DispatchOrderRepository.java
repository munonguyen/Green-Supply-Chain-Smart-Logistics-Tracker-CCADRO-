package com.ccadro.shipment.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.shipment.entity.DispatchOrder;

@Repository
public interface DispatchOrderRepository extends JpaRepository<DispatchOrder, UUID> {
    Optional<DispatchOrder> findByDispatchCode(String dispatchCode);

    Optional<DispatchOrder> findByShipmentId(UUID shipmentId);

    boolean existsByShipmentId(UUID shipmentId);

    boolean existsByShipmentIdAndStatusNotIn(UUID shipmentId, java.util.Collection<String> statuses);

    boolean existsByDispatchCode(String dispatchCode);
}
