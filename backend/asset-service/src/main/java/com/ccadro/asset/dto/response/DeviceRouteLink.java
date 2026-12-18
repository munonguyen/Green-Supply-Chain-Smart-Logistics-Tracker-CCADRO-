package com.ccadro.asset.dto.response;

import java.util.UUID;

import jakarta.validation.constraints.*;

public record DeviceRouteLink(
        UUID tripId, UUID routeVersionId, String tripStatus, String tripCode, Integer versionNumber) {}
