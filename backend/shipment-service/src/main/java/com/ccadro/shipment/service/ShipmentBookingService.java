package com.ccadro.shipment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.shipment.dto.request.ShipmentCreationRequest;
import com.ccadro.shipment.dto.response.ShipmentResponse;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import com.ccadro.shipment.repository.custom.ShipmentBookingRepositoryCustom;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/** One SQL transaction claims a customer request and creates exactly one shipment. */
@Service
@RequiredArgsConstructor
public class ShipmentBookingService {
    private final ShipmentBookingRepositoryCustom queries;

    private final ShipmentService shipments;
    private final ObjectMapper json;

    @Transactional
    public ShipmentResponse create(ShipmentCreationRequest request, String key) {
        if (key == null) return shipments.createShipmentResponse(request);
        if (!key.matches("[A-Za-z0-9_-]{16,64}"))
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Idempotency-Key không hợp lệ");
        String hash = fingerprint(request);
        queries.insertShipmentBookingRequest(request.getCustomerId(), key, hash);
        var row = queries.lockShipmentBookingRequest(request.getCustomerId(), key);
        if (!hash.equals(row.get("payload_hash"))) throw new AppException(ErrorCode.BOOKING_REQUEST_CONFLICT);
        if (row.get("shipment_id") != null)
            return shipments.getShipmentResponseById(
                    UUID.fromString(row.get("shipment_id").toString()));
        var result = shipments.createShipmentResponse(request);
        queries.updateShipmentBookingRequest(result.getId().toString(), request.getCustomerId(), key);
        return result;
    }

    private String fingerprint(ShipmentCreationRequest request) {
        try {
            var sorted = json.convertValue(request, TreeMap.class);
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(json.writeValueAsString(sorted).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException("Cannot fingerprint booking", ex);
        }
    }
}
