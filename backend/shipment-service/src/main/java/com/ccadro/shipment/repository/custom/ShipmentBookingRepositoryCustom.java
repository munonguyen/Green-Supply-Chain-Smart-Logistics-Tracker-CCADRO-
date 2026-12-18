package com.ccadro.shipment.repository.custom;

import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ShipmentBookingRepositoryCustom {
    int insertShipmentBookingRequest(String customerId, String key, String hash);

    Map<String, Object> lockShipmentBookingRequest(String customerId, String key);

    int updateShipmentBookingRequest(String id, String customerId, String key);
}
