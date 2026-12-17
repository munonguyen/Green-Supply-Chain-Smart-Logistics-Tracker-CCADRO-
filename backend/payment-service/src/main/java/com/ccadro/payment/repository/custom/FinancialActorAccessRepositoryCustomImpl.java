package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class FinancialActorAccessRepositoryCustomImpl implements FinancialActorAccessRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Integer countUsers(String username, String customerId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM users u LEFT JOIN companies c ON c.id=u.company_id "
                        + "WHERE u.username=? AND u.is_deleted=false AND u.status='ACTIVE' "
                        + "AND (u.customer_id=? OR c.company_code=?)",
                Integer.class,
                username,
                customerId,
                customerId);
    }

    @Override
    public List<Map<String, Object>> findUsers(String actor) {
        return jdbc.queryForList(
                """
            SELECT COALESCE(NULLIF(u.customer_id, ''), c.company_code) AS customer
            FROM users u
            LEFT JOIN companies c ON c.id=u.company_id
            WHERE u.username=?
              AND u.is_deleted=FALSE
              AND u.status='ACTIVE'
            """,
                actor);
    }
}
