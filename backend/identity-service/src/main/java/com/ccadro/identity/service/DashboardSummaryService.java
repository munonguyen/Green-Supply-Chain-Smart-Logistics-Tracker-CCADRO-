package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.repository.custom.DashboardSummaryRepositoryCustom;

import lombok.RequiredArgsConstructor;

/**
 * Shared-deployment read model: aggregate scalars only, never domain mutations or full entity
 * lists.
 */
@Service
@RequiredArgsConstructor
public class DashboardSummaryService {
    private final DashboardSummaryRepositoryCustom queries;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> summary() {
        var counts = queries.countUsers();
        var finance = queries.countPaymentTransactions();
        var statuses = queries.countVehicle();
        var monthly = queries.findPaymentTransactions();
        return (Map.of(
                "counts",
                counts,
                "finance",
                finance,
                "vehicleStatuses",
                statuses,
                "monthlyRevenue",
                monthly,
                "checkedAt",
                Instant.now()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> operations() {
        var counts = queries.countShipment();
        return (Map.of("counts", counts, "checkedAt", Instant.now()));
    }
}
