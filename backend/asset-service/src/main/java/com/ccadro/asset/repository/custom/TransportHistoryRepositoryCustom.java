package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.asset.dto.response.TransportHistoryEntry;
import com.ccadro.asset.repository.projection.TransportHistoryOwner;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TransportHistoryRepositoryCustom {
    List<UUID> findContainer(Map<String, String> parameters);

    Boolean existsDriver(Map<String, UUID> parameters);

    List<UUID> findStaffProfiles(Map<String, UUID> parameters);

    List<TransportHistoryEntry> findTransportHistory(Map<String, ?> parameters, TransportHistoryOwner owner);
}
