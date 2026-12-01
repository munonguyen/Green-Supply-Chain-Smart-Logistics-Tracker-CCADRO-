package com.ccadro.payment.repository;

import com.ccadro.payment.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<PaymentTransaction> findByTransactionCode(String transactionCode);

    @org.springframework.data.jpa.repository.Query(value =
            "SELECT EXISTS(SELECT 1 FROM payos_orders WHERE transaction_code=:code)", nativeQuery = true)
    boolean hasPayosOrder(@org.springframework.data.repository.query.Param("code") String code);

    @org.springframework.data.jpa.repository.Query(value =
            "SELECT transaction_code FROM payment_transactions WHERE shipment_code=:shipment ORDER BY created_at DESC LIMIT 1", nativeQuery = true)
    Optional<String> findLatestCodeByShipmentCode(@org.springframework.data.repository.query.Param("shipment") String shipment);

    Optional<PaymentTransaction> findTopByShipmentCodeOrderByCreatedAtDesc(String shipmentCode);

    List<PaymentTransaction> findAllByOrderByCreatedAtDesc();

    List<PaymentTransaction> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<PaymentTransaction> findByCustomerIdAndPaymentStatusOrderByCreatedAtDesc(
            String customerId, String paymentStatus);

    List<PaymentTransaction> findByPaymentStatusOrderByCreatedAtDesc(String paymentStatus);
}

