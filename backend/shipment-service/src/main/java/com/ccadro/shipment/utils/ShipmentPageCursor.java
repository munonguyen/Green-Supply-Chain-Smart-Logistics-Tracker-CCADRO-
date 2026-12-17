package com.ccadro.shipment.utils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Position only, never an authorization claim. Customer/status/search predicates still apply. */
public record ShipmentPageCursor(Instant at, UUID id) {
    public String encode() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((at + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    public static ShipmentPageCursor decode(String value) {
        if (value == null) return null;
        try {
            if (value.length() > 200) throw new IllegalArgumentException();
            var parts = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 2) throw new IllegalArgumentException();
            var at = Instant.parse(parts[0]);
            int year = at.atOffset(ZoneOffset.UTC).getYear();
            if (year < 1000 || year > 9999) throw new IllegalArgumentException();
            return new ShipmentPageCursor(at, UUID.fromString(parts[1]));
        } catch (RuntimeException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Con trỏ trang không hợp lệ");
        }
    }
}
