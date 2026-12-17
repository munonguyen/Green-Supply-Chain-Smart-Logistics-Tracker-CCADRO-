package com.ccadro.hubshipper.repository.custom;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;
import com.ccadro.hubshipper.entity.HubLocalShipper;
import com.ccadro.hubshipper.entity.HubShipperCodRemittance;
import com.ccadro.hubshipper.entity.HubShipperShiftSettlement;
import com.ccadro.hubshipper.entity.HubTaskRangeAssignment;
import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.NativePages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class HubPagedWorkspaceRepositoryCustomImpl implements HubPagedWorkspaceRepositoryCustom {
    private final EntityManager em;
    private final JdbcTemplate jdbc;

    private record CollectionSql(String table, String order, String shipperColumn) {}

    private static final Map<Class<?>, CollectionSql> COLLECTIONS = Map.of(
            HubLocalShipper.class, new CollectionSql("hub_local_shipper", "t.shipper_code,t.id", "shipper_code"),
            HubTaskRangeAssignment.class,
                    new CollectionSql("hub_task_range_assignment", "t.assigned_at DESC,t.id DESC", "shipper_code"),
            ContainerCargoManifestItem.class,
                    new CollectionSql("container_cargo_manifest_item", "t.item_code,t.id", "assigned_shipper_code"),
            HubShipperShiftSettlement.class,
                    new CollectionSql("hub_shipper_shift_settlement", "t.settled_at DESC,t.id DESC", "shipper_code"),
            HubShipperCodRemittance.class,
                    new CollectionSql("hub_shipper_cod_remittance", "t.remitted_at DESC,t.id DESC", "shipper_code"));

    @Override
    public <T> PageResult<T> page(
            Class<T> type,
            String hub,
            String shipper,
            PageInput input,
            boolean deletedOnly,
            String search,
            String status) {
        CollectionSql collection = Objects.requireNonNull(COLLECTIONS.get(type), "Unsupported workspace collection");
        var values = new HashMap<String, Object>();
        values.put("hub", hub);
        var where = new StringBuilder(" WHERE t.hub_code=:hub");
        if (shipper != null) {
            where.append(" AND t.").append(collection.shipperColumn()).append("=:shipper");
            values.put("shipper", shipper);
        }
        if (type == ContainerCargoManifestItem.class) {
            input.setQ(search);
            input.validate();
            where.append(deletedOnly ? " AND t.is_deleted=true" : " AND t.is_deleted=false");
            if (search != null && !search.isBlank()) {
                int index = 0;
                for (String token : JpaPages.normalize(search).strip().split("\\s+")) {
                    String key = "term" + index++;
                    where.append(" AND t.search_document LIKE :").append(key).append(" ESCAPE '!'");
                    values.put(key, "%" + JpaPages.escape(token) + "%");
                }
            }
            if (status != null && !status.isBlank() && !"ALL".equals(status)) {
                where.append(" AND t.dispatch_status=:status");
                values.put("status", status);
            }
        }
        return NativePages.query(
                em, type, "SELECT t.* FROM " + collection.table() + " t" + where, collection.order(), values, input);
    }

    @Override
    public PageResult<Map<String, Object>> inbound(String hub, PageInput input) {
        return JdbcPages.query(
                jdbc,
                HubInboundSql.SELECT + " WHERE hub_code=:hub",
                "updated_at DESC,id DESC",
                Map.of("hub", hub),
                input);
    }

    @Override
    public Map<String, Object> summary(String hub, String shipper) {
        var values = new HashMap<String, Object>();
        values.put("hub", hub);
        String where = " WHERE hub_code=:hub";
        if (shipper != null) {
            where += " AND assigned_shipper_code=:shipper";
            values.put("shipper", shipper);
        }
        return new NamedParameterJdbcTemplate(jdbc).queryForMap(SUMMARY + where, values);
    }

    private static final String SUMMARY =
            """
SELECT COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS totalItems,
COUNT(CASE WHEN is_deleted THEN 1 END) AS deletedItems,
COUNT(CASE WHEN NOT is_deleted AND dispatch_status='IN_CONTAINER' THEN 1 END) AS inContainerCount,
COUNT(CASE WHEN NOT is_deleted AND dispatch_status='SYNCED_TO_HUB' THEN 1 END) AS syncedToHubCount,
COUNT(CASE WHEN NOT is_deleted AND dispatch_status IN ('ASSIGNED_TO_SHIPPER','OUT_FOR_DELIVERY') THEN 1 END) AS assignedOrOutCount,
COUNT(CASE WHEN NOT is_deleted AND dispatch_status='DELIVERED_POD' THEN 1 END) AS deliveredCount,
COUNT(CASE WHEN NOT is_deleted AND dispatch_status IN ('NDR_RESCHEDULED','RETURN_PENDING') AND returned_to_hub_at IS NULL THEN 1 END) AS unreturnedCount,
COUNT(CASE WHEN NOT is_deleted AND cod_status='QR_PENDING_CONFIRMATION' THEN 1 END) AS pendingQrCount
FROM container_cargo_manifest_item
""";
}
