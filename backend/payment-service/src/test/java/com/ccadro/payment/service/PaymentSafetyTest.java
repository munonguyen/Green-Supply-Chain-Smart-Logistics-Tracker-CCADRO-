package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.dto.request.CreatePaymentRequest;
import com.ccadro.payment.dto.request.RefundPaymentRequest;
import com.ccadro.payment.entity.PaymentTransaction;
import com.ccadro.payment.mapper.PaymentMapper;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.PaymentAuditLogRepository;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import com.ccadro.payment.repository.custom.PaymentInvoiceRepositoryCustomImpl;

class PaymentSafetyTest {
    private final PaymentTransactionRepository transactions = mock(PaymentTransactionRepository.class);
    private final PaymentAuditLogRepository audit = mock(PaymentAuditLogRepository.class);
    private final B2bContractRepository contracts = mock(B2bContractRepository.class);
    private final PaymentEvidenceService evidence = mock(PaymentEvidenceService.class);
    private final PaymentService service = new PaymentService(
            Mappers.getMapper(PaymentMapper.class), transactions, audit, contracts, new PaymentProperties(), evidence);

    RefundPaymentRequest refund() {
        var request = new RefundPaymentRequest();
        request.setReason("Synthetic independent bank statement checked");
        request.setRefundReference("bank-refund-001");
        request.setRefundedAmountVnd(1000L);
        return request;
    }

    @Test
    void refundRequiresPaidInvoiceAndExactDocumentedAmount() {
        for (String state : List.of("PENDING", "NET30_CREDIT", "CANCELLED")) {
            var invoice = PaymentTransaction.builder()
                    .transactionCode("PAY")
                    .totalAmountVnd(1000L)
                    .paymentStatus(state)
                    .build();
            when(transactions.findByTransactionCode("PAY")).thenReturn(Optional.of(invoice));
            assertThrows(RuntimeException.class, () -> service.refundPayment("PAY", refund()));
            assertEquals(state, invoice.getPaymentStatus());
        }
        var paid = PaymentTransaction.builder()
                .transactionCode("PAY")
                .totalAmountVnd(1000L)
                .paymentStatus("PAID")
                .build();
        when(transactions.findByTransactionCode("PAY")).thenReturn(Optional.of(paid));
        var request = refund();
        request.setRefundedAmountVnd(1001L);
        assertThrows(RuntimeException.class, () -> service.refundPayment("PAY", request));
        verifyNoInteractions(evidence, contracts, audit);
        verify(transactions, never()).save(any());
    }

    @Test
    void sameRefundIsIdempotentDifferentReferenceCannotRefundAgain() {
        var paid = PaymentTransaction.builder()
                .transactionCode("PAY")
                .totalAmountVnd(1000L)
                .paymentStatus("PAID")
                .build();
        when(transactions.findByTransactionCode("PAY")).thenReturn(Optional.of(paid));
        when(transactions.save(any())).thenAnswer(i -> i.getArgument(0));
        service.refundPayment("PAY", refund());
        var time = paid.getRefundedAt();
        service.refundPayment("PAY", refund());
        assertEquals(time, paid.getRefundedAt());
        verify(transactions, times(1)).save(paid);
        var different = refund();
        different.setRefundReference("SECOND-REFUND");
        assertThrows(RuntimeException.class, () -> service.refundPayment("PAY", different));
        verifyNoInteractions(evidence);
    }

    @Test
    void cannotCancelAProviderOrderOrHidePendingMoney() {
        var invoice = PaymentTransaction.builder()
                .transactionCode("PAY")
                .paymentStatus("PENDING")
                .build();
        when(transactions.findByTransactionCode("PAY")).thenReturn(Optional.of(invoice));
        when(transactions.hasPayosOrder("PAY")).thenReturn(true);
        assertThrows(RuntimeException.class, () -> service.cancelPayment("PAY", refund()));
        assertThrows(RuntimeException.class, () -> service.softDeletePayment("PAY", "admin"));
        assertEquals("PENDING", invoice.getPaymentStatus());
        verify(transactions, never()).save(any());
    }

    @Test
    void genericWebhookIsOffByDefault() {
        assertThrows(ResponseStatusException.class, () -> service.processWebhookCallback("VNPAY", null));
        verifyNoInteractions(transactions, evidence);
    }

    @Test
    void decimalMoneyRemainsExactBeyondDoubleIntegerPrecision() {
        assertEquals(450359962737050L, PaymentAmounts.portion(9_007_199_254_740_999L, 0.05));
        assertEquals(1L, PaymentAmounts.portion(1L, .5));
        assertThrows(IllegalArgumentException.class, () -> PaymentAmounts.portion(100, Double.NaN));
    }

    @Test
    void issuingWithoutApprovedSourceCannotTrustBrowserPriceOrDiscount() {
        var jdbc = mock(JdbcTemplate.class);
        var payments = mock(PaymentService.class);
        var issuer = new PaymentInvoiceService(new PaymentInvoiceRepositoryCustomImpl(jdbc), payments);
        var request = new CreatePaymentRequest();
        request.setCustomerId("BUYER");
        request.setShipmentCode("SHIP");
        request.setBaseFreightVnd(1000L);
        request.setPowertrainType("EV");
        assertThrows(ResponseStatusException.class, () -> issuer.issue(request));
        verifyNoInteractions(payments);
    }
}
