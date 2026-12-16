package com.ccadro.shipment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ccadro.shipment.entity.Shipment;

@Repository
public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {
    @Query(value = "SELECT * FROM shipment WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Shipment> findForDispatch(@Param("id") UUID id);

    @Query(
            value = "SELECT (SELECT COUNT(*) FROM dispatch_order WHERE shipment_id=:id AND status IN"
                    + " ('PROCESSING','ASSIGNED')) + (SELECT COUNT(*) FROM trip WHERE shipment_id=:id AND"
                    + " status NOT IN ('COMPLETED','CANCELLED'))",
            nativeQuery = true)
    long countOpenOperations(@Param("id") UUID id);

    @Query(
            value =
                    "SELECT COUNT(*) FROM payment_transactions WHERE shipment_code=:code AND payment_status NOT IN ('CANCELLED','REFUNDED')",
            nativeQuery = true)
    long countUnresolvedPayments(@Param("code") String code);

    Optional<Shipment> findByShipmentCode(String shipmentCode);

    List<Shipment> findByCustomerId(String customerId);

    List<Shipment> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    String SEARCH = " FROM shipment s WHERE (:includeDeleted=true OR s.is_deleted=false) AND (:query IS NULL OR"
            + " TRIM(:query)='' OR s.search_document LIKE CONCAT('%',:query,'%'))";

    @Query(
            value = "SELECT s.*" + SEARCH + " ORDER BY s.created_at DESC,s.id DESC",
            countQuery = "SELECT COUNT(*)" + SEARCH,
            nativeQuery = true)
    Page<Shipment> search(
            @Param("query") String query, @Param("includeDeleted") boolean includeDeleted, Pageable pageable);

    @Query(
            value = "SELECT s.*" + SEARCH + " AND s.customer_id=:customerId ORDER BY s.created_at DESC,s.id DESC",
            countQuery = "SELECT COUNT(*)" + SEARCH + " AND s.customer_id=:customerId",
            nativeQuery = true)
    Page<Shipment> searchByCustomer(
            @Param("customerId") String customerId,
            @Param("query") String query,
            @Param("includeDeleted") boolean includeDeleted,
            Pageable pageable);
}
