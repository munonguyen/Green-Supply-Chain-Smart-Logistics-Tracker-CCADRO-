package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PayosRepositoryCustomImpl implements PayosRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertPayosOrders(String code, Long totalAmountVnd, String shipmentCode, String customerId) {
        return jdbc.update(
                "INSERT INTO payos_orders (transaction_code, amount_vnd, shipment_code, customer_id) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE transaction_code=payos_orders.transaction_code",
                code,
                totalAmountVnd,
                shipmentCode,
                customerId);
    }

    @Override
    public List<Map<String, Object>> findPayosOrders(String customerId, String shipmentCode) {
        return jdbc.queryForList(
                "SELECT * FROM payos_orders WHERE customer_id=? AND shipment_code=?", customerId, shipmentCode);
    }

    @Override
    public int updatePayosOrders(String link, String state, long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders SET payment_link_id=?,provider_state=?,last_checked_at=now(),"
                        + "next_check_at=DATE_ADD(now(),INTERVAL 5 MINUTE),reconciliation_status='PENDING',reconciliation_note=NULL WHERE order_code=? AND provider_state<>'PAID' AND reconciliation_status<>'MATCHED'",
                link,
                state,
                orderCode);
    }

    @Override
    public List<Map<String, Object>> findPayosOrdersForWebhook(long orderCode) {
        return jdbc.queryForList("SELECT * FROM payos_orders WHERE order_code=?", orderCode);
    }

    @Override
    public List<Map<String, Object>> findPayosOrdersForReconcile(String code) {
        return jdbc.queryForList("SELECT * FROM payos_orders WHERE transaction_code=?", code);
    }

    @Override
    public int updatePayosOrdersForApplyRemote(String state, long paid, String reference, long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders SET provider_state=?,amount_paid_vnd=?,provider_reference=?,"
                        + "last_checked_at=now(),next_check_at=DATE_ADD(now(),INTERVAL 5 MINUTE),reconciliation_status='PENDING' WHERE order_code=? AND (reconciliation_status<>'MATCHED' OR ?='PAID') AND (provider_state<>'PAID' OR ?='PAID')",
                state,
                paid,
                reference,
                orderCode,
                state,
                state);
    }

    @Override
    public int applySettledPayment(long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders o SET reconciliation_status='MATCHED',reconciliation_note=NULL,next_check_at=DATE_ADD(now(),INTERVAL 1 DAY) WHERE order_code=? AND provider_state IN ('CANCELLED','EXPIRED') AND amount_paid_vnd=0 AND EXISTS(SELECT 1 FROM payment_transactions p WHERE p.transaction_code=o.transaction_code AND p.payment_status='CANCELLED')",
                orderCode);
    }

    @Override
    public String findCompanies(String customerId) {
        return jdbc.queryForObject(
                "SELECT company_email FROM companies WHERE company_code=? AND kyc_status='VERIFIED' AND is_deleted=false",
                String.class,
                customerId);
    }

    @Override
    public int insertPaymentAuditLogs(UUID randomUUID, String transactionCode, String previous, String reference) {
        return jdbc.update(
                "INSERT INTO payment_audit_logs(id,transaction_code,event_type,previous_status,new_status,actor,detail) VALUES (?,?,'PAYOS_CONFIRMED',?,'PAID','PAYOS',?)",
                randomUUID,
                transactionCode,
                previous,
                reference);
    }

    @Override
    public int cancelPendingPayment(long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders SET reconciliation_status='MATCHED',reconciliation_note=NULL,next_check_at=DATE_ADD(now(),INTERVAL 1 DAY) WHERE order_code=?",
                orderCode);
    }

    @Override
    public int updatePayosOrdersForUnknown(long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders SET provider_state=CASE WHEN provider_state='PAID' THEN provider_state ELSE 'UNKNOWN' END,"
                        + "reconciliation_status='REVIEW_REQUIRED',reconciliation_note='Provider result unknown; retry same order',last_checked_at=now(),next_check_at=DATE_ADD(now(),INTERVAL 5 MINUTE) WHERE order_code=? AND reconciliation_status<>'MATCHED'",
                orderCode);
    }

    @Override
    public int updatePayosOrdersForReview(String note, long orderCode) {
        return jdbc.update(
                "UPDATE payos_orders SET reconciliation_status='REVIEW_REQUIRED',reconciliation_note=?,"
                        + "last_checked_at=now(),next_check_at=DATE_ADD(now(),INTERVAL 10 MINUTE) WHERE order_code=?",
                note,
                orderCode);
    }

    @Override
    public Integer countB2bContracts(String shipmentCode, String customerId, Long baseFreightVnd) {
        return jdbc.queryForObject(
                """
            SELECT count(*)
            FROM b2b_contracts c
            JOIN contract_review r ON r.contract_number=c.contract_number
            JOIN shipment s ON s.shipment_code=c.shipment_code AND s.customer_id=c.customer_id
            WHERE NOT s.is_deleted AND s.status<>'CANCELLED' AND c.shipment_code=?
              AND c.customer_id=?
              AND c.is_deleted=FALSE
              AND r.status='APPROVED'
              AND c.contract_status IN ('SIGNED_ACTIVE','SETTLED')
              AND CASE WHEN c.contract_status='SETTLED' THEN c.final_settlement_vnd ELSE c.contract_value_vnd END=?
            """,
                Integer.class,
                shipmentCode,
                customerId,
                baseFreightVnd);
    }
}
