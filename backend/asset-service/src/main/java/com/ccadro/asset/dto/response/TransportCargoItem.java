package com.ccadro.asset.dto.response;

import java.math.BigDecimal;

public record TransportCargoItem(
        String itemCode, String name, String category, BigDecimal weightKg, Integer parcelCount) {}
