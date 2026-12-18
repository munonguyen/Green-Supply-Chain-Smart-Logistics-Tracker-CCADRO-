package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface DashboardSummaryRepositoryCustom {
    Map<String, Object> countUsers();

    Map<String, Object> countPaymentTransactions();

    List<Map<String, Object>> countVehicle();

    List<Map<String, Object>> findPaymentTransactions();

    Map<String, Object> countShipment();
}
