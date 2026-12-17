package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentJourneyRepositoryCustomImpl implements PaymentJourneyRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findPaymentTransactions(String code) {
        return jdbc.queryForList(
                """
SELECT transaction_code,invoice_number,shipment_code,customer_id,payment_status,base_freight_vnd,green_esg_discount_vnd,
       vat_amount_vnd,total_amount_vnd,confirmation_source,paid_at,created_at,refunded_at,refund_reference,refunded_amount_vnd
FROM payment_transactions
WHERE transaction_code=?
  AND NOT is_deleted
""",
                code);
    }

    @Override
    public List<Map<String, Object>> findB2bContracts(Object shipmentCode, Object customerId) {
        return jdbc.queryForList(
                """
            SELECT c.contract_number,r.status AS review_status,r.reviewed_at
            FROM b2b_contracts c
            LEFT JOIN contract_review r USING(contract_number)
            WHERE c.shipment_code=?
              AND c.customer_id=?
              AND NOT c.is_deleted
            ORDER BY c.created_at DESC,c.id DESC
            LIMIT 1
            """,
                shipmentCode,
                customerId);
    }

    @Override
    public List<Map<String, Object>> findPaymentEvidence(String code) {
        return jdbc.queryForList(
                """
SELECT e.id,e.delivery_status,e.created_at,i.status AS inbox_status,i.accepted_at,i.attempts,
       i.status_callback_pending
FROM payment_evidence e
LEFT JOIN payment_email_inbox i ON i.event_id=e.id
WHERE e.transaction_code=?
""",
                code);
    }

    @Override
    public List<Map<String, Object>> findPayosOrders(String code) {
        return jdbc.queryForList(
                "SELECT provider_state,reconciliation_status,amount_paid_vnd,last_checked_at,CASE WHEN provider_state IN ('CANCELLED','EXPIRED') AND amount_paid_vnd=0 AND last_checked_at>DATE_SUB(now(),INTERVAL 5 MINUTE) THEN 1 ELSE 0 END AS can_cancel FROM payos_orders WHERE transaction_code=?",
                code);
    }
}
