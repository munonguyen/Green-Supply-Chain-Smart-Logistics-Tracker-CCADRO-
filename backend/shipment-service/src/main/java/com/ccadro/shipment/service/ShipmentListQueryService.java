package com.ccadro.shipment.service;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.dto.response.ShipmentPageResponse;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.mapper.ShipmentMapper;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class ShipmentListQueryService {
    private final EntityManager em;
    private final ShipmentMapper shipments;
    private final JdbcTemplate jdbc;

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public PageEnvelope<ShipmentPageResponse> shipments(
            PageInput input, String status, String customerId, String after) {
        return response(list(input, status, customerId, null, after), input);
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public PageEnvelope<ShipmentPageResponse> customer(
            String customerId,
            PageInput input,
            String status,
            String containerType,
            String after,
            ServiceActor caller) {
        if (!Objects.equals(customerId, caller.customerId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return response(list(input, status, caller.customerId(), containerType, after), input);
    }

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public Map<String, Object> summary() {
        var data = jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN NOT is_deleted THEN 1
                         END) AS active, COUNT(CASE WHEN is_deleted THEN 1
                                               END) AS deleted,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status IN ('IN_TRANSIT', 'EN_ROUTE') THEN 1
                         END) AS in_transit, COUNT(CASE WHEN NOT is_deleted
                                                            AND status = 'DEVIATION_ALERT' THEN 1
                                                   END) AS deviation,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status = 'PLANNED' THEN 1
                         END) AS planned
            FROM shipment
            """);
        data.putAll(carbonSummary(null));
        data.put(
                "statuses",
                jdbc.queryForList(
                        "SELECT status,is_deleted,count(*) AS count FROM shipment GROUP BY status,is_deleted"));
        return data;
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public Map<String, Object> ownSummary(String customerId, ServiceActor caller) {
        if (!Objects.equals(caller.customerId(), customerId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var data = jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN NOT is_deleted THEN 1
                         END) AS active, COUNT(CASE WHEN is_deleted THEN 1
                                               END) AS deleted,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status IN ('IN_TRANSIT', 'EN_ROUTE') THEN 1
                         END) AS in_transit, COUNT(CASE WHEN NOT is_deleted
                                                            AND status = 'COMPLETED' THEN 1
                                                   END) AS completed,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status = 'PLANNED' THEN 1
                         END) AS planned
            FROM shipment
            WHERE customer_id = ?
            """,
                caller.customerId());
        data.putAll(carbonSummary(caller.customerId()));
        data.put(
                "statuses",
                jdbc.queryForList(
                        "SELECT status,is_deleted,count(*) AS count FROM shipment WHERE customer_id=? GROUP BY"
                                + " status,is_deleted",
                        caller.customerId()));
        return data;
    }

    private PageResult<Shipment> list(
            PageInput input, String status, String owner, String containerType, String after) {
        input.validate();
        StringBuilder sql = new StringBuilder("SELECT s.* FROM shipment s WHERE 1=1");
        Map<String, Object> params = new HashMap<>();
        if (input.isDeletedOnly()) sql.append(" AND s.is_deleted=true");
        else if (!input.isIncludeDeleted()) sql.append(" AND s.is_deleted=false");
        if (owner != null && !owner.isBlank()) {
            sql.append(" AND s.customer_id=:owner");
            params.put("owner", owner);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND s.status=:status");
            params.put("status", status);
        }
        var cursor = ShipmentPageCursor.decode(after);
        if (cursor != null) {
            if (input.isIncludeTotal())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Con trỏ dùng với includeTotal=false");
            sql.append(" AND (s.created_at<:_afterAt OR (s.created_at=:_afterAt AND s.id<:_afterId))");
            params.put("_afterAt", java.sql.Timestamp.from(cursor.at()));
            params.put("_afterId", cursor.id().toString());
        }
        String linked = " FROM container c WHERE NOT c.is_deleted AND (c.assigned_shipment_id=s.id OR"
                + " (c.assigned_shipment_id IS NULL AND c.assigned_shipment_code=s.shipment_code))";
        if (containerType != null && !containerType.isBlank()) {
            sql.append(" AND (s.container_type_required=:type OR EXISTS(SELECT 1"
                    + linked
                    + " AND (c.container_type=:type OR c.iso_type=:type)))");
            params.put("type", containerType);
        }
        if (input.getQ() != null && !input.getQ().isBlank()) {
            int i = 0;
            for (String token : JpaPages.normalize(input.getQ()).strip().split("\\s+")) {
                String key = "term" + i++;
                // UNION in a derived JOIN is materialized once. IN/UNION can become a
                // dependent subquery and rescan every container for each shipment in MySQL.
                String ownerTerm = params.containsKey("owner") ? " AND customer_id=:owner" : "";
                String match = " JOIN (SELECT id FROM shipment WHERE search_document LIKE :"
                        + key
                        + " ESCAPE '!'"
                        + ownerTerm
                        + " UNION SELECT assigned_shipment_id AS id FROM container WHERE NOT"
                        + " is_deleted AND assigned_shipment_id IS NOT NULL AND search_document LIKE :"
                        + key
                        + " ESCAPE '!' UNION SELECT linked.id FROM shipment linked JOIN container c ON"
                        + " c.assigned_shipment_code=linked.shipment_code WHERE c.assigned_shipment_id IS"
                        + " NULL AND NOT c.is_deleted AND c.search_document LIKE :"
                        + key
                        + " ESCAPE '!') m"
                        + i
                        + " ON m"
                        + i
                        + ".id=s.id";
                int where = sql.indexOf(" WHERE 1=1");
                sql.insert(where, match);
                params.put(key, "%" + JpaPages.escape(token) + "%");
            }
        }
        return NativePages.query(
                em,
                Shipment.class,
                sql.toString(),
                "s.created_at DESC,s.id DESC",
                params,
                input,
                cursor == null ? input.offset() : 0);
    }

    private PageEnvelope<ShipmentPageResponse> response(PageResult<Shipment> rows, PageInput input) {
        String next = null;
        if (!input.isIncludeTotal() && rows.hasNext() && !rows.content().isEmpty()) {
            var last = rows.content().get(rows.content().size() - 1);
            next = new ShipmentPageCursor(last.getCreatedAt(), last.getId()).encode();
        }
        return PageEnvelope.of(new ShipmentPageResponse(rows.map(shipments::toResponse), next));
    }

    private Map<String, Object> carbonSummary(String owner) {
        String sql =
                """
SELECT count(*) AS co2_samples,sum(baseline_co2e_kg) AS baseline_co2,sum(ccadro_co2e_kg) AS actual_co2,
       sum(baseline_co2e_kg-ccadro_co2e_kg) AS saved_co2
FROM (
SELECT r.shipment_id,r.baseline_co2e_kg,r.ccadro_co2e_kg,
       ROW_NUMBER() OVER(PARTITION BY r.shipment_id
                         ORDER BY r.evaluated_at DESC, r.id DESC) AS rn
FROM carbon_benchmark_result r
JOIN shipment s ON s.id=r.shipment_id
WHERE NOT s.is_deleted
  AND r.comparability_status='COMPARABLE'
"""
                        + (owner == null ? "" : " AND s.customer_id=?")
                        + ") latest WHERE rn=1";
        return owner == null ? jdbc.queryForMap(sql) : jdbc.queryForMap(sql, owner);
    }
}
