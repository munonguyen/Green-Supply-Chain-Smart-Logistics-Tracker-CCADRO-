package com.ccadro.payment.service;

import java.util.Arrays;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FinancialActorAccess {
    private final JdbcTemplate jdbc;

    public void requireCustomer(String customerId, String username, String scope) {
        if (username == null || username.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (isAdmin(scope)) return;
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM users u LEFT JOIN companies c ON c.id=u.company_id "
                        + "WHERE u.username=? AND u.is_deleted=false AND u.status='ACTIVE' "
                        + "AND (u.customer_id=? OR c.company_code=?)",
                Integer.class,
                username,
                customerId,
                customerId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public String effectiveCustomer(String requested, String actor, String scope) {
        if (isAdmin(scope)) return requested;
        if (requested != null && !requested.isBlank()) {
            requireCustomer(requested, actor, scope);
            return requested;
        }
        var rows = jdbc.queryForList(
                """
            SELECT COALESCE(NULLIF(u.customer_id, ''), c.company_code) AS customer
            FROM users u
            LEFT JOIN companies c ON c.id=u.company_id
            WHERE u.username=?
              AND u.is_deleted=FALSE
              AND u.status='ACTIVE'
            """,
                actor);
        if (rows.isEmpty() || rows.get(0).get("customer") == null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return rows.get(0).get("customer").toString();
    }

    public void requireAdmin(String scope) {
        if (!isAdmin(scope)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private boolean isAdmin(String scope) {
        return scope != null && Arrays.asList(scope.split("\s+")).contains("ROLE_ADMIN");
    }
}
