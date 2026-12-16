package com.ccadro.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.payment.entity.PaymentTransaction;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<PaymentTransaction> findByTransactionCode(String transactionCode);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            value =
                    "INSERT INTO payment_manual_receipts(bank_reference,transaction_code,amount_vnd) VALUES(:reference,:code,:amount)",
            nativeQuery = true)
    void reserveManualReceipt(
            @org.springframework.data.repository.query.Param("reference") String reference,
            @org.springframework.data.repository.query.Param("code") String code,
            @org.springframework.data.repository.query.Param("amount") long amount);

    @org.springframework.data.jpa.repository.Query(
            value = "SELECT COUNT(*) FROM payos_orders WHERE transaction_code=:code",
            nativeQuery = true)
    long countPayosOrdersForCode(@org.springframework.data.repository.query.Param("code") String code);

    @org.springframework.data.jpa.repository.Query(
            value =
                    "SELECT order_code FROM payos_orders WHERE transaction_code=:code AND provider_state IN ('CANCELLED','EXPIRED') AND amount_paid_vnd=0 AND last_checked_at>DATE_SUB(now(),INTERVAL 5 MINUTE) FOR UPDATE",
            nativeQuery = true)
    Optional<Long> lockClosedUnpaidProviderOrder(@org.springframework.data.repository.query.Param("code") String code);

    default boolean hasPayosOrder(String code) {
        // MySQL EXISTS returns a numeric scalar; do not cast its JDBC value to Boolean.
        return countPayosOrdersForCode(code) > 0;
    }

    @org.springframework.data.jpa.repository.Query(
            value =
                    "SELECT transaction_code FROM payment_transactions WHERE shipment_code=:shipment AND customer_id=:customer ORDER BY created_at DESC,id DESC LIMIT 1",
            nativeQuery = true)
    Optional<String> findLatestCodeByShipmentCodeAndCustomerId(
            @org.springframework.data.repository.query.Param("shipment") String shipment,
            @org.springframework.data.repository.query.Param("customer") String customer);

    Optional<PaymentTransaction> findTopByShipmentCodeOrderByCreatedAtDesc(String shipmentCode);

    List<PaymentTransaction> findAllByOrderByCreatedAtDesc();

    List<PaymentTransaction> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<PaymentTransaction> findByCustomerIdAndPaymentStatusOrderByCreatedAtDesc(
            String customerId, String paymentStatus);

    List<PaymentTransaction> findByPaymentStatusOrderByCreatedAtDesc(String paymentStatus);

    interface SummaryTotals {
        long getTotalTransactions();

        long getDeletedCount();

        long getPaidCount();

        long getPendingCount();

        long getNet30Count();

        long getRefundedCount();

        long getTotalPaidVnd();

        long getTotalPendingVnd();

        long getTotalNet30Vnd();

        long getTotalGreenDiscountVnd();

        double getTotalCo2SavedKg();
    }

    @org.springframework.data.jpa.repository.Query(
            value =
                    """
            SELECT COUNT(*) AS `totalTransactions`,

              (SELECT COUNT(*)
               FROM payment_transactions AS d
               WHERE d.is_deleted
                 AND (CAST(:customer AS CHAR) IS NULL
                      OR d.customer_id = :customer)) AS `deletedCount`, COUNT(CASE WHEN payment_status = 'PAID' THEN 1
                                                                              END) AS `paidCount`,
                   COUNT(CASE WHEN payment_status = 'PENDING' THEN 1
                         END) AS `pendingCount`, COUNT(CASE WHEN payment_status = 'NET30_CREDIT' THEN 1
                                                       END) AS `net30Count`,
                   COUNT(CASE WHEN payment_status = 'REFUNDED' THEN 1
                         END) AS `refundedCount`, COALESCE(SUM(CASE WHEN payment_status = 'PAID' THEN total_amount_vnd
                                                               END), 0) AS `totalPaidVnd`,
                   COALESCE(SUM(CASE WHEN payment_status = 'PENDING' THEN total_amount_vnd
                                END), 0) AS `totalPendingVnd`,
                   COALESCE(SUM(CASE WHEN payment_status = 'NET30_CREDIT' THEN total_amount_vnd
                                END), 0) AS `totalNet30Vnd`,
                   COALESCE(SUM(CASE WHEN payment_status NOT IN ('REFUNDED','CANCELLED') THEN green_esg_discount_vnd
                                END), 0) AS `totalGreenDiscountVnd`, COALESCE(SUM(CASE
                                                                                      WHEN payment_status NOT IN ('REFUNDED','CANCELLED') THEN co2_saved_kg
                                                                                  END),
                                                                       0) AS `totalCo2SavedKg`
            FROM payment_transactions
            WHERE (CAST(:customer AS CHAR) IS NULL
                   OR customer_id = :customer)
            """,
            nativeQuery = true)
    SummaryTotals summarize(@org.springframework.data.repository.query.Param("customer") String customer);
}
