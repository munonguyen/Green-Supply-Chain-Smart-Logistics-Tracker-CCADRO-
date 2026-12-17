package com.ccadro.incident.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.ccadro.incident.entity.FieldIncident;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class IncidentQueryRepositoryCustomImpl implements IncidentQueryRepositoryCustom {
    private final EntityManager em;

    @Override
    public PageResult<FieldIncident> findIncidents(
            PageInput input, String status, String severity, UUID tripId, UUID driverId) {
        return JpaPages.query(
                em,
                FieldIncident.class,
                input,
                filters("status", status, "severity", severity, "tripId", tripId, "driverId", driverId));
    }
}
