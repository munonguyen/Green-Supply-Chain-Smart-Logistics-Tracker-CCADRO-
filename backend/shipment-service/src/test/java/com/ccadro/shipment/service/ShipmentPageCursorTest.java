package com.ccadro.shipment.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.shipment.utils.ShipmentPageCursor;

class ShipmentPageCursorTest {
    @Test
    void preservesTimestampPrecisionAndStableIdTieBreaker() {
        var cursor = new ShipmentPageCursor(Instant.parse("2026-12-01T00:00:00.123456Z"), UUID.randomUUID());
        assertEquals(cursor, ShipmentPageCursor.decode(cursor.encode()));
        assertNull(ShipmentPageCursor.decode(null));
    }

    @Test
    void invalidContinuationIsRejectedBeforeBuildingSql() {
        for (String value : new String[] {
            "", "not-a-cursor", "a".repeat(201), Base64.getUrlEncoder().encodeToString("invalid|uuid".getBytes())
        })
            assertEquals(
                    400,
                    assertThrows(ResponseStatusException.class, () -> ShipmentPageCursor.decode(value))
                            .getStatusCode()
                            .value());
    }
}
