package com.ccadro.shipment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.shipment.dto.request.ShipmentCreationRequest;
import com.ccadro.shipment.dto.response.ShipmentResponse;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/** One SQL transaction claims a customer request and creates exactly one shipment. */
@Service
@RequiredArgsConstructor
public class ShipmentBookingService {
    private final JdbcTemplate db;
    private final ShipmentService shipments;
    private final ObjectMapper json;

    @Transactional
    public ShipmentResponse create(ShipmentCreationRequest request, String key) {
        if (key == null) return shipments.createShipmentResponse(request);
        if (!key.matches("[A-Za-z0-9_-]{16,64}"))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Idempotency-Key không hợp lệ");
        String hash = fingerprint(request);
        db.update(
                "INSERT INTO shipment_booking_request(customer_id,request_key,payload_hash) VALUES (?,?,?)"
                        + " ON DUPLICATE KEY UPDATE request_key=VALUES(request_key)",
                request.getCustomerId(),
                key,
                hash);
        var row = db.queryForMap(
                "SELECT payload_hash,shipment_id FROM shipment_booking_request WHERE customer_id=? AND"
                        + " request_key=? FOR UPDATE",
                request.getCustomerId(),
                key);
        if (!hash.equals(row.get("payload_hash"))) throw new AppException(ErrorCode.BOOKING_REQUEST_CONFLICT);
        if (row.get("shipment_id") != null)
            return shipments.getShipmentResponseById(
                    UUID.fromString(row.get("shipment_id").toString()));
        var result = shipments.createShipmentResponse(request);
        db.update(
                "UPDATE shipment_booking_request SET shipment_id=? WHERE customer_id=? AND request_key=?",
                result.getId().toString(),
                request.getCustomerId(),
                key);
        return result;
    }

    private String fingerprint(ShipmentCreationRequest request) {
        try {
            var sorted = json.convertValue(request, TreeMap.class);
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(json.writeValueAsString(sorted).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Cannot fingerprint booking", ex);
        }
    }
}
