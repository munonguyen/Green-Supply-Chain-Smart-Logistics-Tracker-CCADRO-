package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentReconciliationJobRepositoryCustomImpl implements PaymentReconciliationJobRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findPayosOrders() {
        return jdbc.queryForList(
                "SELECT * FROM payos_orders WHERE next_check_at<=now() AND (check_claim_until IS NULL OR check_claim_until<now()) ORDER BY next_check_at,order_code LIMIT 20");
    }

    @Override
    public int updatePayosOrders(long code) {
        return jdbc.update(
                "UPDATE payos_orders SET check_claim_until=DATE_ADD(now(),INTERVAL 2 MINUTE) "
                        + "WHERE order_code=? AND (check_claim_until IS NULL OR check_claim_until<now())",
                code);
    }

    @Override
    public int updatePayosOrdersForReconcileDue(long code) {
        return jdbc.update("UPDATE payos_orders SET check_claim_until=NULL WHERE order_code=?", code);
    }
}
