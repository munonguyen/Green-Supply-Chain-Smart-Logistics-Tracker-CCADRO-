package com.ccadro.hubshipper.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.HubShipperCodRemittance;

@Repository
public interface HubShipperCodRemittanceRepository extends JpaRepository<HubShipperCodRemittance, UUID> {
    @org.springframework.data.jpa.repository.Query(
            "select r.shipperCode from HubShipperCodRemittance r where r.receiptCode = :code")
    java.util.Optional<String> findShipperCodeByReceiptCode(
            @org.springframework.data.repository.query.Param("code") String code);

    java.util.Optional<HubShipperCodRemittance> findByReceiptCode(String receiptCode);

    java.util.Optional<HubShipperCodRemittance> findFirstByShipperCodeAndConfirmationStatusOrderByCreatedAtDesc(
            String shipperCode, String confirmationStatus);

    List<HubShipperCodRemittance> findByHubCodeOrderByRemittedAtDesc(String hubCode);

    List<HubShipperCodRemittance> findByShipperCodeOrderByRemittedAtDesc(String shipperCode);
}
