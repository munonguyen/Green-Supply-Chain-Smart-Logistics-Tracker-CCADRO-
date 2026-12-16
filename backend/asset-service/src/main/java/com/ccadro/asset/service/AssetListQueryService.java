package com.ccadro.asset.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.response.*;
import com.ccadro.asset.entity.*;
import com.ccadro.asset.mapper.*;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class AssetListQueryService {
    private final EntityManager em;
    private final AssetService assets;
    private final ContainerListFilter containerFilters;
    private final JdbcTemplate jdbc;
    private final VehicleMapper vehicles;
    private final DriverMapper drivers;
    private final ContainerMapper containers;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageResult<VehicleResponse> vehicles(PageInput input, String status) {
        return JpaPages.query(em, Vehicle.class, input, filters("status", status))
                .map(vehicles::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public PageResult<DriverResponse> drivers(PageInput input, String status, String licenseClass) {
        return JpaPages.query(em, Driver.class, input, filters("status", status, "licenseClass", licenseClass))
                .map(drivers::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public PageResult<ContainerResponse> containers(
            PageInput input, String status, UUID driverId, Map<String, String> filters, ServiceActor caller) {
        if (driver(caller.scope())) {
            driverId = assets.getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        return JpaPages.query(
                        em,
                        Container.class,
                        input,
                        filters("status", status, "assignedDriverId", driverId, "containerType", filters.get("type")),
                        "createdAt",
                        true,
                        containerFilters.build(filters))
                .map(containers::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public Map<String, Object> containerSummary(ServiceActor caller) {
        UUID driverId = driver(caller.scope())
                ? assets.getCurrentDriverProfile(caller.username(), caller.scope())
                        .getId()
                : null;
        var values = driverId == null ? Map.<String, Object>of() : Map.<String, Object>of("driver", driverId);
        String where = " WHERE NOT is_deleted" + (driverId == null ? "" : " AND assigned_driver_id=:driver");
        var named = new NamedParameterJdbcTemplate(jdbc);
        var data = new LinkedHashMap<String, Object>();
        data.put(
                "statuses",
                named.queryForList(
                        "SELECT status,count(*) AS count FROM container" + where + " GROUP BY status", values));
        data.put(
                "attention",
                JpaPages.count(
                        em,
                        Container.class,
                        new PageInput(),
                        filters("assignedDriverId", driverId),
                        containerFilters.build(Map.of("attentionOnly", "true"))));
        return data;
    }

    @PreAuthorize(ServicePermissions.CUSTOMER)
    public List<ContainerResponse> ownContainers(List<UUID> shipmentIds, ServiceActor caller) {
        if (caller.customerId() == null || caller.customerId().isBlank() || !caller.hasRole("CUSTOMER"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (shipmentIds.size() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tối đa 100 vận đơn");
        if (shipmentIds.isEmpty()) return List.of();
        @SuppressWarnings("unchecked")
        List<Container> rows = em.createNativeQuery(
                        """
            SELECT c.*
            FROM container c
            JOIN shipment s ON s.id=c.assigned_shipment_id
            WHERE NOT c.is_deleted
              AND s.customer_id=:customerId
              AND s.id IN (:ids)
            UNION ALL
            SELECT c.*
            FROM container c
            JOIN shipment s ON s.shipment_code=c.assigned_shipment_code
            WHERE c.assigned_shipment_id IS NULL
              AND NOT c.is_deleted
              AND s.customer_id=:customerId
              AND s.id IN (:ids)
            LIMIT 100
            """,
                        Container.class)
                .setParameter("customerId", caller.customerId())
                .setParameter("ids", shipmentIds)
                .getResultList();
        return rows.stream().map(containers::toResponse).toList();
    }

    @PreAuthorize(ServicePermissions.CUSTOMER)
    public PageResult<Map<String, Object>> ownDrivers(
            PageInput input, String status, String licenseClass, ServiceActor caller) {
        if (caller.customerId().isBlank() || !caller.hasRole("CUSTOMER"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String own = " FROM shipment s WHERE NOT s.is_deleted AND s.customer_id=:customerId AND"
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
        return JdbcPages.query(
                jdbc,
                sql,
                "created_at DESC,id DESC",
                Map.of(
                        "customerId",
                        caller.customerId(),
                        "status",
                        Objects.toString(status, ""),
                        "license",
                        Objects.toString(licenseClass, ""),
                        "q",
                        q,
                        "term",
                        "%" + JpaPages.escape(q) + "%"),
                input);
    }

    private boolean driver(String scope) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_DRIVER");
    }
}
