package com.ccadro.asset.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.Driver;
import com.ccadro.asset.entity.Vehicle;
import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class AssetQueryRepositoryCustomImpl implements AssetQueryRepositoryCustom {
    private final JdbcTemplate jdbc;
    private final EntityManager em;
    private final ContainerListFilter containerFilters;

    @Override
    public PageResult<Map<String, Object>> ownDrivers(
            PageInput input, String status, String licenseClass, String customerId) {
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
                        customerId,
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

    @Override
    public Map<String, Object> containerSummary(UUID driverId) {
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

    @Override
    public PageResult<Vehicle> findVehicles(PageInput input, String status) {
        return JpaPages.query(em, Vehicle.class, input, filters("status", status));
    }

    @Override
    public PageResult<Driver> findDrivers(PageInput input, String status, String licenseClass) {
        return JpaPages.query(em, Driver.class, input, filters("status", status, "licenseClass", licenseClass));
    }

    @Override
    public PageResult<Container> findContainers(
            PageInput input, String status, UUID driverId, Map<String, String> options) {
        return JpaPages.query(
                em,
                Container.class,
                input,
                filters("status", status, "assignedDriverId", driverId, "containerType", options.get("type")),
                "createdAt",
                true,
                containerFilters.build(options));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Container> findContainer(String customerId, List<UUID> shipmentIds) {
        return em.createNativeQuery(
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
                .setParameter("customerId", customerId)
                .setParameter("ids", shipmentIds)
                .getResultList();
    }
}
