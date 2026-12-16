package com.ccadro.payment.service;

import static com.ccadro.security.support.TestActors.actor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.dto.request.ConfirmPaymentRequest;
import com.ccadro.payment.dto.request.RefundPaymentRequest;

class PaymentApplicationActorTest {
    final PaymentService payments = mock(PaymentService.class);
    final PayosService payos = mock(PayosService.class);
    final PaymentApplicationService application = new PaymentApplicationService(
            payos, payments, mock(PaymentInvoiceService.class), mock(FinancialActorAccess.class));

    @Test
    void confirmationCannotUseTheActorSuppliedInTheBody() {
        var request = new ConfirmPaymentRequest();
        request.setActor("forged");
        application.confirmPayment("TX", request, actor("verified-admin", "ROLE_ADMIN"));
        assertEquals("verified-admin", request.getActor());
        verify(payments).confirmPayment("TX", request);
    }

    @Test
    void refundCannotUseTheActorSuppliedInTheBody() {
        var request = new RefundPaymentRequest();
        request.setActor("forged");
        application.refundPayment("TX", request, actor("verified-admin", "ROLE_ADMIN"));
        assertEquals("verified-admin", request.getActor());
        verify(payments).refundPayment("TX", request);
    }

    @Test
    void cancellationCannotUseTheActorSuppliedInTheBody() {
        var request = new RefundPaymentRequest();
        request.setActor("forged");
        application.cancelPayment("TX", request, actor("verified-admin", "ROLE_ADMIN"));
        assertEquals("verified-admin", request.getActor());
        verify(payments).cancelPayment("TX", request);
    }

    @Test
    void unsupportedCheckoutIsRejectedBeforeContactingTheProvider() {
        var error = assertThrows(
                ResponseStatusException.class,
                () -> application.createCheckoutSession("TX", "OTHER", actor("customer", "ROLE_CUSTOMER")));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(payos, payments);
    }
}
