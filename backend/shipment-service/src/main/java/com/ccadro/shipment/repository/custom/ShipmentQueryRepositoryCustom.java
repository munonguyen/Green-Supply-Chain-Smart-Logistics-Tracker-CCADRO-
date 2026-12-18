package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.shipment.entity.Shipment;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ShipmentQueryRepositoryCustom {
    PageResult<Shipment> list(PageInput input, String status, String owner, String containerType, String after);

    Map<String, Object> carbonSummary(String owner);

    Map<String, Object> countShipment();

    List<Map<String, Object>> countShipmentForSummary();

    Map<String, Object> countShipmentForOwnSummary(String customerId);

    List<Map<String, Object>> countStatusesByCustomer(String customerId);
}
