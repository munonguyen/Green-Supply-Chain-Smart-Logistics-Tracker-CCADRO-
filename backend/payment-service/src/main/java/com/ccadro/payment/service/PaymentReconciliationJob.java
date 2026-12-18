package com.ccadro.payment.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.repository.custom.PaymentReconciliationJobRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Small bounded polling loop. The lease limits duplicate queries; SQL invoice locks protect money. */
@Component
@RequiredArgsConstructor
public class PaymentReconciliationJob {
    private final PaymentReconciliationJobRepositoryCustom queries;

    private final PayosService payos;
    private final PaymentProperties properties;

    @Scheduled(fixedDelayString = "${ccadro.payment.reconciliation-delay-ms:60000}")
    public void reconcileDue() {
        if (!properties.isReconciliationEnabled()
                || properties.getPayosApiKey().isBlank()
                || properties.getPayosClientId().isBlank()
                || properties.getPayosChecksumKey().isBlank()
                || properties.getPayosReturnUrl().isBlank()
                || properties.getPayosCancelUrl().isBlank()) return;
        var orders = queries.findPayosOrders();
        for (var order : orders) {
            long code = ((Number) order.get("order_code")).longValue();
            int claimed = queries.updatePayosOrders(code);
            if (claimed != 1) continue;
            try {
                payos.reconcileOrder(order);
            } catch (RuntimeException retryLater) {
                // Per-order state is durable. Continue the batch; never create another charge on failure.
            } finally {
                queries.updatePayosOrdersForReconcileDue(code);
            }
        }
    }
}
