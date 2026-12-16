package com.ccadro.hubshipper.service;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.response.HubShipperWorkspaceResponse;
import com.ccadro.hubshipper.entity.*;
import com.ccadro.hubshipper.mapper.HubWorkspaceMapper;
import com.ccadro.hubshipper.repository.*;
import com.ccadro.hubshipper.validate.HubIsolationValidator;
import com.ccadro.pagination.*;

import lombok.RequiredArgsConstructor;

/** Bounded display queries. Accounting and mutation guards always read the full required scope. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class HubPagedWorkspaceService {
    private final EntityManager em;
    private final JdbcTemplate jdbc;
    private final LocalDistributionHubRepository hubs;
    private final HubLocalShipperRepository shippers;
    private final HubShipperPolicyRepository policies;
    private final ContainerCargoManifestItemRepository items;
    private final HubIsolationValidator access;
    private final HubWorkspaceMapper mapper;

    public record Result(
            HubShipperWorkspaceResponse workspace, Map<String, Object> pages, Map<String, Object> summary) {}

    private record Scope(String hub, HubLocalShipper active, String onlyShipper) {}

    private Scope scope(String hub, String selected, HubAuthContext actor) {
        access.validateHubReadIsolation(actor, hub);
        String code = actor.isShipperScoped() ? actor.assignedShipperCode() : selected;
        HubLocalShipper active = null;
        if (code != null && !code.isBlank()) {
            active = shippers.findByShipperCode(code.trim())
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Shipper"));
        } else if (actor.isShipperScoped()) {
            active = shippers.findFirstByAccountUsernameIgnoreCase(actor.username())
                    .orElse(null);
        }
        String resolved = !actor.isAdmin() ? actor.assignedHubCode() : hub;
        if (resolved == null || resolved.isBlank()) resolved = active == null ? "HUB-DINHBANG-BN" : active.getHubCode();
        access.validateShipperHubLink(actor, active, resolved);
        if (active != null) access.validateShipperBelongsToHub(resolved, active);
        return new Scope(resolved, active, active == null ? null : active.getShipperCode());
    }

    private PageInput input(Map<String, String> params, String collection) {
        var input = new PageInput();
        input.setIncludeTotal(false);
        try {
            input.setPage(Integer.parseInt(params.getOrDefault(collection + "Page", "0")));
            input.setSize(Integer.parseInt(params.getOrDefault("size", "20")));
        } catch (NumberFormatException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trang hoặc kích thước không hợp lệ");
        }
        return input.validate();
    }

    private <T> List<T> page(
            Class<T> type,
            String table,
            String order,
            String shipperColumn,
            Scope scope,
            Map<String, String> request,
            Map<String, Object> metadata,
            String collection,
            String extra,
            Map<String, Object> extraValues) {
        var values = new HashMap<String, Object>();
        values.put("hub", scope.hub());
        values.putAll(extraValues);
        String where = " WHERE t.hub_code=:hub" + extra;
        if (scope.onlyShipper() != null) {
            where += " AND t." + shipperColumn + "=:shipper";
            values.put("shipper", scope.onlyShipper());
        }
        var result = NativePages.query(
                em, type, "SELECT t.* FROM " + table + " t" + where, order, values, input(request, collection));
        metadata.put(collection, metadata(result));
        return result.content();
    }

    private Map<String, Object> metadata(PageResult<?> page) {
        return Map.of(
                "page",
                page.page(),
                "size",
                page.size(),
                "numberOfElements",
                page.content().size(),
                "hasNext",
                page.hasNext());
    }

    public Result read(Map<String, String> request, HubAuthContext actor) {
        var scope = scope(request.get("hubCode"), request.get("shipperCode"), actor);
        var hub = hubs.findByHubCode(scope.hub())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Trụ sở"));
        var pages = new LinkedHashMap<String, Object>();
        var visibleShippers = page(
                HubLocalShipper.class,
                "hub_local_shipper",
                "t.shipper_code,t.id",
                "shipper_code",
                scope,
                request,
                pages,
                "hubShippers",
                "",
                Map.of());
        var active = scope.active() != null
                ? scope.active()
                : shippers.findFirstByHubCodeOrderByShipperCodeAsc(scope.hub()).orElse(null);
        var ranges = page(
                HubTaskRangeAssignment.class,
                "hub_task_range_assignment",
                "t.assigned_at DESC,t.id DESC",
                "shipper_code",
                scope,
                request,
                pages,
                "rangeAssignments",
                "",
                Map.of());
        String deleted = Boolean.parseBoolean(request.getOrDefault("deletedOnly", "false"))
                ? " AND t.is_deleted=true"
                : " AND t.is_deleted=false";
        var values = new HashMap<String, Object>();
        String extra = deleted;
        String q = request.get("q");
        var validation = new PageInput();
        validation.setQ(q);
        validation.validate();
        if (q != null && !q.isBlank()) {
            int n = 0;
            for (String token : JpaPages.normalize(q).strip().split("\\s+")) {
                String key = "term" + n++;
                extra += " AND t.search_document LIKE :" + key + " ESCAPE '!'";
                values.put(key, "%" + JpaPages.escape(token) + "%");
            }
        }
        String status = request.get("status");
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            extra += " AND t.dispatch_status=:status";
            values.put("status", status);
        }
        var manifest = page(
                ContainerCargoManifestItem.class,
                "container_cargo_manifest_item",
                "t.item_code,t.id",
                "assigned_shipper_code",
                scope,
                request,
                pages,
                "manifestItems",
                extra,
                values);
        var settlements = page(
                HubShipperShiftSettlement.class,
                "hub_shipper_shift_settlement",
                "t.settled_at DESC,t.id DESC",
                "shipper_code",
                scope,
                request,
                pages,
                "shiftSettlements",
                "",
                Map.of());
        var receipts = page(
                HubShipperCodRemittance.class,
                "hub_shipper_cod_remittance",
                "t.remitted_at DESC,t.id DESC",
                "shipper_code",
                scope,
                request,
                pages,
                "codRemittances",
                "",
                Map.of());
        var workspace = mapper.workspace(
                scope.hub(),
                hub,
                policies.findByHubCode(scope.hub()).orElse(null),
                active,
                visibleShippers,
                ranges,
                manifest,
                settlements,
                receipts);
        if (actor.isShipperScoped()) {
            workspace.setIncomingHandovers(List.of());
            pages.put("incomingHandovers", Map.of("page", 0, "size", 20, "numberOfElements", 0, "hasNext", false));
        } else {
            var inbound = JdbcPages.query(
                    jdbc,
                    HubInboundQuery.SELECT + " WHERE hub_code=:hub",
                    "updated_at DESC,id DESC",
                    Map.of("hub", scope.hub()),
                    input(request, "incomingHandovers"));
            workspace.setIncomingHandovers(inbound.content());
            pages.put("incomingHandovers", metadata(inbound));
        }
        var aggregateValues = new HashMap<String, Object>();
        aggregateValues.put("hub", scope.hub());
        String aggregateWhere = " WHERE hub_code=:hub";
        if (scope.onlyShipper() != null) {
            aggregateWhere += " AND assigned_shipper_code=:shipper";
            aggregateValues.put("shipper", scope.onlyShipper());
        }
        var summary = new NamedParameterJdbcTemplate(jdbc)
                .queryForMap(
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
"""
                                + aggregateWhere,
                        aggregateValues);
        return new Result(workspace, pages, summary);
    }

    public ContainerCargoManifestItem item(String code, HubAuthContext actor) {
        access.requireAuthenticatedContext(actor);
        var item = items.findByItemCode(code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy kiện hàng"));
        access.validateHubReadIsolation(actor, item.getHubCode());
        if (actor.isShipperScoped() && !Objects.equals(actor.assignedShipperCode(), item.getAssignedShipperCode()))
            throw new SecurityException("Kiện hàng không thuộc Shipper");
        return item;
    }
}
