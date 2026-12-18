package com.ccadro.incident.repository.custom;

import java.util.UUID;

import com.ccadro.incident.entity.FieldIncident;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface IncidentQueryRepositoryCustom {
    PageResult<FieldIncident> findIncidents(
            PageInput input, String status, String severity, UUID tripId, UUID driverId);
}
