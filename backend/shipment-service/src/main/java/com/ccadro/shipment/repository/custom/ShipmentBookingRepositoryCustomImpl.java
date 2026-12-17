package com.ccadro.shipment.repository.custom;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ShipmentBookingRepositoryCustomImpl implements ShipmentBookingRepositoryCustom {
    private final JdbcTemplate db;

    @Override
    public int insertShipmentBookingRequest(String customerId, String key, String hash) {
        return db.update(
                "INSERT INTO shipment_booking_request(customer_id,request_key,payload_hash) VALUES (?,?,?)"
                        + " ON DUPLICATE KEY UPDATE request_key=VALUES(request_key)",
                customerId,
                key,
                hash);
    }

    @Override
    public Map<String, Object> lockShipmentBookingRequest(String customerId, String key) {
        return db.queryForMap(
                "SELECT payload_hash,shipment_id FROM shipment_booking_request WHERE customer_id=? AND"
                        + " request_key=? FOR UPDATE",
                customerId,
                key);
    }

    @Override
    public int updateShipmentBookingRequest(String id, String customerId, String key) {
        return db.update(
                "UPDATE shipment_booking_request SET shipment_id=? WHERE customer_id=? AND request_key=?",
                id,
                customerId,
                key);
    }
}
