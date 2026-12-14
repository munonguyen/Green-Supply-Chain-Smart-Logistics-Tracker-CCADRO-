package com.ccadro.incident.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.incident.dto.response.FieldIncidentResponse;
import com.ccadro.incident.entity.FieldIncident;
import com.ccadro.incident.mapper.FieldIncidentMapper;
import com.ccadro.pagination.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;
  private final FieldIncidentMapper incidents;
  private final com.ccadro.incident.service.IncidentActorAccess access;

  @GetMapping("/incidents/page")
  public PageEnvelope<PageResult<FieldIncidentResponse>> incidents(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String severity,
      @RequestParam(required = false) UUID tripId,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    UUID own = access.driverFilter(actor, scope);
    access.requireTrip(tripId, actor, scope);
    if (own != null) {
      input.setIncludeDeleted(false);
      input.setDeletedOnly(false);
    }
    return PageEnvelope.of(
        JpaPages.query(
                em,
                FieldIncident.class,
                input,
                filters("status", status, "severity", severity, "tripId", tripId, "driverId", own))
            .map(incidents::toResponse));
  }
}
