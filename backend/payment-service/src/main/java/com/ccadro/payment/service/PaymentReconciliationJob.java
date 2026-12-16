package com.ccadro.payment.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ccadro.payment.configuration.PaymentProperties;

import lombok.RequiredArgsConstructor;

/** Small bounded polling loop. The lease limits duplicate queries; SQL invoice locks protect money. */
@Component
@RequiredArgsConstructor
public class PaymentReconciliationJob {
    private final JdbcTemplate jdbc;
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
        var orders = jdbc.queryForList(
                "SELECT * FROM payos_orders WHERE next_check_at<=now() AND (check_claim_until IS NULL OR check_claim_until<now()) ORDER BY next_check_at,order_code LIMIT 20");
        for (var order : orders) {
            long code = ((Number) order.get("order_code")).longValue();
            int claimed = jdbc.update(
                    "UPDATE payos_orders SET check_claim_until=DATE_ADD(now(),INTERVAL 2 MINUTE) "
                            + "WHERE order_code=? AND (check_claim_until IS NULL OR check_claim_until<now())",
                    code);
            if (claimed != 1) continue;
            try {
                payos.reconcileOrder(order);
            } catch (RuntimeException retryLater) {
                // Per-order state is durable. Continue the batch; never create another charge on failure.
            } finally {
                jdbc.update("UPDATE payos_orders SET check_claim_until=NULL WHERE order_code=?", code);
            }
        }
    }
}
