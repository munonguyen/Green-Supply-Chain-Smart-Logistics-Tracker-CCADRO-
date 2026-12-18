package com.ccadro.payment.service;

import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.dto.request.CreatePaymentRequest;
import com.ccadro.payment.dto.response.PaymentTransactionResponse;
import com.ccadro.payment.repository.custom.PaymentInvoiceRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Durable idempotency boundary for public invoice issuance. */
@Service
@RequiredArgsConstructor
public class PaymentInvoiceService {
    private final PaymentInvoiceRepositoryCustom queries;

    private final PaymentService payments;

    @Transactional
    public PaymentTransactionResponse issue(CreatePaymentRequest request) {
        String customer = request.getCustomerId().trim();
        String shipment = request.getShipmentCode().trim();
        queries.insertPaymentInvoiceSlots(customer, shipment);
        queries.lockPaymentInvoiceSlots(customer, shipment);
        var existing = queries.findPaymentTransactions(customer, shipment);
        if (existing.size() > 1) throw conflict("Vận đơn có nhiều hóa đơn cũ, cần ADMIN đối soát");
        if (!existing.isEmpty()) {
            var invoice = payments.getByTransactionCode(
                    existing.get(0).get("transaction_code").toString());
            if (Boolean.TRUE.equals(invoice.getIsDeleted())) throw conflict("Hóa đơn đã lưu trữ, cần ADMIN kiểm tra");
            // The durable invoice is authoritative on retries. Never reserve credit or charge again.
            return invoice;
        }
        var rows = queries.lockB2bContracts(customer, shipment);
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
