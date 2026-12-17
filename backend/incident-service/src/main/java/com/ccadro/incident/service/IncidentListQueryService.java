package com.ccadro.incident.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.incident.dto.response.FieldIncidentResponse;
import com.ccadro.incident.mapper.FieldIncidentMapper;
import com.ccadro.incident.repository.custom.IncidentQueryRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class IncidentListQueryService {
    private final IncidentQueryRepositoryCustom queries;

    private final FieldIncidentMapper incidents;
    private final IncidentActorAccess access;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageResult<FieldIncidentResponse> incidents(
            PageInput input, String status, String severity, UUID tripId, ServiceActor caller) {
        UUID own = access.driverFilter(caller.username(), caller.scope());
        access.requireTrip(tripId, caller.username(), caller.scope());
        if (own != null) {
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        return queries.findIncidents(
                        input, filters("status", status, "severity", severity, "tripId", tripId, "driverId", own))
                .map(incidents::toResponse);
    }
}
