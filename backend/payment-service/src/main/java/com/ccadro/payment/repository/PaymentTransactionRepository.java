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
    interface SummaryTotals {
        long getTotalTransactions();long getDeletedCount();long getPaidCount();long getPendingCount();long getNet30Count();long getRefundedCount();
        long getTotalPaidVnd();long getTotalPendingVnd();long getTotalNet30Vnd();long getTotalGreenDiscountVnd();double getTotalCo2SavedKg();
    }
    @org.springframework.data.jpa.repository.Query(value="""
      SELECT count(*) AS "totalTransactions",
       (SELECT count(*) FROM payment_transactions d WHERE d.is_deleted AND (CAST(:customer AS text) IS NULL OR d.customer_id=:customer)) AS "deletedCount",
       count(*) FILTER(WHERE payment_status='PAID') AS "paidCount",
       count(*) FILTER(WHERE payment_status='PENDING') AS "pendingCount",
       count(*) FILTER(WHERE payment_status='NET30_CREDIT') AS "net30Count",
       count(*) FILTER(WHERE payment_status='REFUNDED') AS "refundedCount",
       coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='PAID'),0) AS "totalPaidVnd",
       coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='PENDING'),0) AS "totalPendingVnd",
       coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='NET30_CREDIT'),0) AS "totalNet30Vnd",
       coalesce(sum(green_esg_discount_vnd) FILTER(WHERE payment_status<>'REFUNDED'),0) AS "totalGreenDiscountVnd",
       coalesce(sum(co2_saved_kg) FILTER(WHERE payment_status<>'REFUNDED'),0) AS "totalCo2SavedKg"
      FROM payment_transactions WHERE is_deleted=false
       AND (CAST(:customer AS text) IS NULL OR customer_id=:customer)
      """,nativeQuery=true)
    SummaryTotals summarize(@org.springframework.data.repository.query.Param("customer")String customer);

}

