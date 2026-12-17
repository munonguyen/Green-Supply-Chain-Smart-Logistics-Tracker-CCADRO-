package com.ccadro.hubshipper.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.response.HubShipperWorkspaceResponse;
import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;
import com.ccadro.hubshipper.entity.HubLocalShipper;
import com.ccadro.hubshipper.entity.HubShipperCodRemittance;
import com.ccadro.hubshipper.entity.HubShipperShiftSettlement;
import com.ccadro.hubshipper.entity.HubTaskRangeAssignment;
import com.ccadro.hubshipper.mapper.HubWorkspaceMapper;
import com.ccadro.hubshipper.repository.ContainerCargoManifestItemRepository;
import com.ccadro.hubshipper.repository.HubLocalShipperRepository;
import com.ccadro.hubshipper.repository.HubShipperPolicyRepository;
import com.ccadro.hubshipper.repository.LocalDistributionHubRepository;
import com.ccadro.hubshipper.repository.custom.HubPagedWorkspaceRepositoryCustom;
import com.ccadro.hubshipper.validation.HubIsolationValidator;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

/** Bounded display queries. Accounting and mutation guards always read the full required scope. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class HubPagedWorkspaceService {
    private final HubPagedWorkspaceRepositoryCustom queries;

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
            Class<T> type, Scope scope, Map<String, String> request, Map<String, Object> metadata, String collection) {
        PageInput pageInput = input(request, collection);
        var result = queries.page(
                type,
                scope.hub(),
                scope.onlyShipper(),
                pageInput,
                Boolean.parseBoolean(request.getOrDefault("deletedOnly", "false")),
                request.get("q"),
                request.get("status"));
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
        var visibleShippers = page(HubLocalShipper.class, scope, request, pages, "hubShippers");
        var active = scope.active() != null
                ? scope.active()
                : shippers.findFirstByHubCodeOrderByShipperCodeAsc(scope.hub()).orElse(null);
        var ranges = page(HubTaskRangeAssignment.class, scope, request, pages, "rangeAssignments");
        var manifest = page(ContainerCargoManifestItem.class, scope, request, pages, "manifestItems");
        var settlements = page(HubShipperShiftSettlement.class, scope, request, pages, "shiftSettlements");
        var receipts = page(HubShipperCodRemittance.class, scope, request, pages, "codRemittances");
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
            var inbound = queries.inbound(scope.hub(), input(request, "incomingHandovers"));
            workspace.setIncomingHandovers(inbound.content());
            pages.put("incomingHandovers", metadata(inbound));
        }
        var summary = queries.summary(scope.hub(), scope.onlyShipper());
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
