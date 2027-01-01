package com.ccadro.asset.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.asset.dto.response.*;
import com.ccadro.asset.entity.*;
import com.ccadro.asset.mapper.*;
import com.ccadro.asset.service.AssetService;
import com.ccadro.pagination.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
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
  private final AssetService assets;
  private final com.ccadro.asset.service.ContainerListFilter containerFilters;
  private final JdbcTemplate jdbc;
  private final VehicleMapper vehicles;
  private final DriverMapper drivers;
  private final ContainerMapper containers;

  private boolean driver(String scope) {
    return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_DRIVER");
  }

  @GetMapping("/assets/vehicles/page")
  public PageEnvelope<PageResult<VehicleResponse>> vehicles(
      @ModelAttribute PageInput input, @RequestParam(required = false) String status) {
    return PageEnvelope.of(
        JpaPages.query(em, Vehicle.class, input, filters("status", status))
            .map(vehicles::toResponse));
  }

  @GetMapping("/assets/drivers/page")
  public PageEnvelope<PageResult<DriverResponse>> drivers(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String licenseClass) {
    return PageEnvelope.of(
        JpaPages.query(
                em, Driver.class, input, filters("status", status, "licenseClass", licenseClass))
            .map(drivers::toResponse));
  }

  @GetMapping("/assets/containers/page")
  public PageEnvelope<PageResult<ContainerResponse>> containers(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) UUID driverId,
      @RequestHeader(value = "X-Auth-Username", required = false) String actor,
      @RequestHeader(value = "X-Auth-Scope", required = false) String scope,
      @RequestParam Map<String, String> filters) {
    if (driver(scope)) {
      driverId = assets.getCurrentDriverProfile(actor, scope).getId();
      input.setIncludeDeleted(false);
      input.setDeletedOnly(false);
    }
    return PageEnvelope.of(
        JpaPages.query(
                em,
                Container.class,
                input,
                filters(
                    "status",
                    status,
                    "assignedDriverId",
                    driverId,
                    "containerType",
                    filters.get("type")),
                "createdAt",
                true,
                containerFilters.build(filters))
            .map(containers::toResponse));
  }

  @GetMapping("/assets/containers/summary")
  public PageEnvelope<Map<String, Object>> containerSummary(
      @RequestHeader(value = "X-Auth-Username", required = false) String actor,
      @RequestHeader(value = "X-Auth-Scope", required = false) String scope) {
    UUID driverId = driver(scope) ? assets.getCurrentDriverProfile(actor, scope).getId() : null;
    var values =
        driverId == null ? Map.<String, Object>of() : Map.<String, Object>of("driver", driverId);
    var named = new NamedParameterJdbcTemplate(jdbc);
    var data = new LinkedHashMap<String, Object>();
    data.put(
        "statuses",
        driverId == null
            ? named.queryForList(
                "SELECT status,count(*) AS count FROM container WHERE NOT is_deleted GROUP BY status",
                values)
            : named.queryForList(
                "SELECT status,count(*) AS count FROM container WHERE NOT is_deleted AND assigned_driver_id=:driver GROUP BY status",
                values));
    data.put(
        "attention",
        JpaPages.count(
            em,
            Container.class,
            new PageInput(),
            filters("assignedDriverId", driverId),
            containerFilters.build(Map.of("attentionOnly", "true"))));
    return PageEnvelope.of(data);
  }

  @GetMapping("/assets/customer/containers")
  public PageEnvelope<List<ContainerResponse>> ownContainers(
      @RequestParam List<UUID> shipmentIds,
      @RequestHeader("X-Auth-Customer-Id") String owner,
      @RequestHeader("X-Auth-Scope") String scope) {
    if (owner == null
        || owner.isBlank()
        || !Arrays.asList(scope.split("\\s+")).contains("ROLE_CUSTOMER"))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    if (shipmentIds.size() > 100)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tối đa 100 vận đơn");
    if (shipmentIds.isEmpty()) return PageEnvelope.of(List.of());
    @SuppressWarnings("unchecked")
    List<Container> rows =
        em.createNativeQuery(
                """
            SELECT c.*
            FROM container c
            JOIN shipment s ON s.id=c.assigned_shipment_id
            WHERE NOT c.is_deleted
              AND s.customer_id=:owner
              AND s.id IN (:ids)
            UNION ALL
            SELECT c.*
            FROM container c
            JOIN shipment s ON s.shipment_code=c.assigned_shipment_code
            WHERE c.assigned_shipment_id IS NULL
              AND NOT c.is_deleted
              AND s.customer_id=:owner
              AND s.id IN (:ids)
            LIMIT 100
            """,
                Container.class)
            .setParameter("owner", owner)
            .setParameter("ids", shipmentIds)
            .getResultList();
    return PageEnvelope.of(rows.stream().map(containers::toResponse).toList());
  }

  @GetMapping("/assets/customer/drivers/page")
  public PageEnvelope<PageResult<Map<String, Object>>> ownDrivers(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String licenseClass,
      @RequestHeader("X-Auth-Customer-Id") String owner,
      @RequestHeader("X-Auth-Scope") String scope) {
    if (owner.isBlank() || !Arrays.asList(scope.split("\\s+")).contains("ROLE_CUSTOMER"))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    String own =
        " FROM shipment s WHERE NOT s.is_deleted AND s.customer_id=:owner AND"
            + " (s.assigned_driver_id=d.id OR EXISTS(SELECT 1 FROM container c WHERE NOT"
            + " c.is_deleted AND c.assigned_driver_id=d.id AND (c.assigned_shipment_id=s.id OR"
            + " (c.assigned_shipment_id IS NULL AND c.assigned_shipment_code=s.shipment_code))))";
    String sql =
        """
            SELECT *
            FROM (
            SELECT d.id,d.driver_code AS `driverCode`,d.full_name AS `fullName`,d.phone,d.license_class AS `licenseClass`,
                   d.assigned_vehicle_plate AS `assignedVehiclePlate`,d.created_at,CASE WHEN EXISTS(
            SELECT 1
            """
            + own
            + " AND s.status IN('EN_ROUTE','IN_TRANSIT')) THEN 'ON_TRIP' WHEN d.status"
            + " IN('INACTIVE','SUSPENDED') THEN 'INACTIVE' ELSE 'AVAILABLE' END AS `liveStatus`"
            + " FROM driver d WHERE NOT d.is_deleted AND EXISTS(SELECT 1"
            + own
            + ")) directory WHERE (:status='' OR `liveStatus`=:status) AND (:license='' OR"
            + " `licenseClass`=:license) AND (:q='' OR"
            + " unaccent_immutable(LOWER(CONCAT_WS(' ',`fullName`,`driverCode`,phone,`assignedVehiclePlate`))) LIKE :term ESCAPE '!')";
    String q = JpaPages.normalize(Objects.toString(input.getQ(), "").strip());
    return PageEnvelope.of(
        JdbcPages.query(
            jdbc,
            sql,
            "created_at DESC,id DESC",
            Map.of(
                "owner",
                owner,
                "status",
                Objects.toString(status, ""),
                "license",
                Objects.toString(licenseClass, ""),
                "q",
                q,
                "term",
                "%" + JpaPages.escape(q) + "%"),
            input));
  }
}
