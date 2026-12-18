package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentInvoiceRepositoryCustomImpl implements PaymentInvoiceRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertPaymentInvoiceSlots(String customer, String shipment) {
        return jdbc.update(
                "INSERT INTO payment_invoice_slots(customer_id,shipment_code) VALUES(?,?) "
                        + "ON DUPLICATE KEY UPDATE shipment_code=payment_invoice_slots.shipment_code",
                customer,
                shipment);
    }

    @Override
    public List<Map<String, Object>> lockPaymentInvoiceSlots(String customer, String shipment) {
        return jdbc.queryForList(
                "SELECT shipment_code FROM payment_invoice_slots WHERE customer_id=? AND shipment_code=? FOR UPDATE",
                customer,
                shipment);
    }

    @Override
    public List<Map<String, Object>> findPaymentTransactions(String customer, String shipment) {
        return jdbc.queryForList(
                "SELECT transaction_code FROM payment_transactions WHERE customer_id=? AND shipment_code=? ORDER BY created_at,id LIMIT 2",
                customer,
                shipment);
    }

    @Override
    public List<Map<String, Object>> lockB2bContracts(String customer, String shipment) {
        return jdbc.queryForList(
                """
        SELECT c.contract_value_vnd,c.final_settlement_vnd,c.contract_status,c.customer_name,
               s.origin_name,s.destination_name,COALESCE(v.fuel_type,'UNSPECIFIED') AS fuel_type
        FROM b2b_contracts c
        JOIN contract_review r ON r.contract_number=c.contract_number
        JOIN shipment s ON s.shipment_code=c.shipment_code AND s.customer_id=c.customer_id
        LEFT JOIN vehicle v ON v.id=s.assigned_vehicle_id AND NOT v.is_deleted
        WHERE c.customer_id=? AND c.shipment_code=? AND c.contract_type='SPOT_TRIP'
          AND c.contract_status IN ('SIGNED_ACTIVE','SETTLED') AND r.status='APPROVED'
          AND r.signed_pdf IS NOT NULL AND OCTET_LENGTH(r.signed_pdf)>0
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(CAST(r.document_snapshot AS JSON), '$.contractValueVnd')) AS SIGNED)=c.contract_value_vnd
          AND NOT c.is_deleted AND NOT s.is_deleted AND s.status<>'CANCELLED'
        ORDER BY c.created_at DESC,c.id DESC LIMIT 1 FOR UPDATE
        """,
                customer,
                shipment);
    }
}
