package com.ccadro.payment.service;

import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.dto.request.CreatePaymentRequest;
import com.ccadro.payment.dto.response.PaymentTransactionResponse;

import lombok.RequiredArgsConstructor;

/** Durable idempotency boundary for public invoice issuance. */
@Service
@RequiredArgsConstructor
public class PaymentInvoiceService {
    private final JdbcTemplate jdbc;
    private final PaymentService payments;

    @Transactional
    public PaymentTransactionResponse issue(CreatePaymentRequest request) {
        String customer = request.getCustomerId().trim();
        String shipment = request.getShipmentCode().trim();
        jdbc.update(
                "INSERT INTO payment_invoice_slots(customer_id,shipment_code) VALUES(?,?) "
                        + "ON DUPLICATE KEY UPDATE shipment_code=payment_invoice_slots.shipment_code",
                customer,
                shipment);
        jdbc.queryForList(
                "SELECT shipment_code FROM payment_invoice_slots WHERE customer_id=? AND shipment_code=? FOR UPDATE",
                customer,
                shipment);
        var existing = jdbc.queryForList(
                "SELECT transaction_code FROM payment_transactions WHERE customer_id=? AND shipment_code=? ORDER BY created_at,id LIMIT 2",
                customer,
                shipment);
        if (existing.size() > 1) throw conflict("Vận đơn có nhiều hóa đơn cũ, cần ADMIN đối soát");
        if (!existing.isEmpty()) {
            var invoice = payments.getByTransactionCode(
                    existing.get(0).get("transaction_code").toString());
            if (Boolean.TRUE.equals(invoice.getIsDeleted())) throw conflict("Hóa đơn đã lưu trữ, cần ADMIN kiểm tra");
            // The durable invoice is authoritative on retries. Never reserve credit or charge again.
            return invoice;
        }
        var rows = jdbc.queryForList(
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
        if (rows.isEmpty()) throw conflict("Cần vận đơn và hợp đồng chuyến đã duyệt trước khi phát hành hóa đơn");
        var source = rows.get(0);
        long base = ((Number) source.get(
                        "SETTLED".equals(source.get("contract_status"))
                                ? "final_settlement_vnd"
                                : "contract_value_vnd"))
                .longValue();
        if (base < 1000 || !Objects.equals(request.getBaseFreightVnd(), base))
            throw conflict("Giá đã thay đổi hoặc không hợp lệ; tải lại giá hợp đồng từ máy chủ");
        request.setCustomerId(customer);
        request.setShipmentCode(shipment);
        request.setCustomerName(Objects.toString(source.get("customer_name"), ""));
        request.setOriginName(Objects.toString(source.get("origin_name"), ""));
        request.setDestinationName(Objects.toString(source.get("destination_name"), ""));
        request.setPowertrainType(Objects.toString(source.get("fuel_type"), "UNSPECIFIED"));
        request.setCo2SavedKg(0.0); // No measured baseline supports a monetary CO2-saving claim.
        return payments.createPayment(request);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
