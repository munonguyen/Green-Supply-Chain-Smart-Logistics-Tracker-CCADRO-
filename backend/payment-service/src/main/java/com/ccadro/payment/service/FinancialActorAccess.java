package com.ccadro.payment.service;

import java.util.Arrays;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.payment.repository.custom.FinancialActorAccessRepositoryCustom;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FinancialActorAccess {
    private final FinancialActorAccessRepositoryCustom queries;

    public void requireCustomerRole(String scope) {
        if (scope == null || !Arrays.asList(scope.split("\s+")).contains("ROLE_CUSTOMER")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    public void requireCustomer(String customerId, String username, String scope) {
        if (username == null || username.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (isAdmin(scope)) return;
        Integer count = queries.countUsers(username, customerId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public String effectiveCustomer(String requested, String actor, String scope) {
        if (isAdmin(scope)) return requested;
        if (requested != null && !requested.isBlank()) {
            requireCustomer(requested, actor, scope);
            return requested;
        }
        var rows = queries.findUsers(actor);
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
