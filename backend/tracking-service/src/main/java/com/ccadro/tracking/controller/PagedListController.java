package com.ccadro.tracking.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.pagination.*;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.service.DriverTripAccess;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;
  private final DriverTripAccess access;

  @GetMapping("/tracking/trips/page")
  public PageEnvelope<PageResult<Trip>> trips(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) List<UUID> shipmentIds,
      @RequestParam(required = false) String status,
      @RequestHeader(value = "X-Auth-Username", required = false) String actor,
      @RequestHeader(value = "X-Auth-Scope", required = false) String scope) {
    if (shipmentIds != null && shipmentIds.size() > 100)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Tối đa 100 vận đơn mỗi lần tra cứu");
    if (access.isDriver(scope)) {
      driverId = access.resolve(actor);
      input.setIncludeDeleted(false);
      input.setDeletedOnly(false);
    }
    return PageEnvelope.of(
        JpaPages.query(
            em,
            Trip.class,
            input,
            filters(
                "driverId",
                driverId,
                "shipmentId",
                shipmentId != null ? shipmentId : shipmentIds,
                "status",
                status)));
  }
}
