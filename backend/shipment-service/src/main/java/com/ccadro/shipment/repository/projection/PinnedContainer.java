package com.ccadro.shipment.repository.projection;

import java.util.UUID;

public record PinnedContainer(UUID id, boolean matches) {}
