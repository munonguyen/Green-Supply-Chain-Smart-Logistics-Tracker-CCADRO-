package com.ccadro.asset.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TransportHistoryEntry(
        UUID id,
        String tripCode,
        String shipmentCode,
        String containerCode,
        String driverCode,
        String driverName,
        String plateNumber,
        String status,
        String origin,
        String destination,
        Instant recordedAt,
        Instant departedAt,
        Instant arrivedAt,
        BigDecimal declaredWeightTons,
        boolean manifestOnly,
        boolean cargoSnapshot,
        List<TransportCargoItem> items) {}
