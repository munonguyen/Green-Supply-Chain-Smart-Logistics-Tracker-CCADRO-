package com.ccadro.asset.warehouse;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import jakarta.validation.Validation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.ContainerCargoManifestItem;
import com.ccadro.asset.repository.custom.WarehouseRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.tracing.Tracer;

@Service
@Transactional(readOnly = true)
public class WarehouseService {
    private final WarehouseRepositoryCustom queries;

    public record Actor(String username, String scope, String customerId, String hubCode) {
        public Actor(String username, String scope, String customerId) {
            this(username, scope, customerId, null);
        }
    }

    private final ObjectMapper json;
    private final Tracer tracer;
    private final Map<String, String> signingKeys;

    public WarehouseService(
            WarehouseRepositoryCustom queries,
            ObjectMapper json,
            Tracer tracer,
            @Value("${ccadro.warehouse.external-signing-keys-json:{}}") String keys) {
        this.queries = queries;
        this.json = json;
        this.tracer = tracer;
        try {
            this.signingKeys = json.readValue(keys, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Invalid warehouse signing-key configuration");
        }
    }

    public PageResult<Map<String, Object>> warehouses(Actor actor, PageInput page) {
        read(actor);
        return queries.findWarehouseRegistry(Map.of("owner", ownerFilter(actor)), page)
                .map(row -> {
                    row.put(
                            "externalVerificationConfigured",
                            signingKeys.containsKey(Objects.toString(row.get("external_key_alias"), "")));
                    return row;
                });
    }

    public PageResult<Map<String, Object>> balances(String code, Actor actor, PageInput page) {
        source(code, actor, false);
        return queries.findWarehouseBalance(Map.of("code", code), page);
    }

    public PageResult<Map<String, Object>> releases(Actor actor, PageInput page) {
        read(actor);
        return queries.findWarehouseRelease(Map.of("owner", ownerFilter(actor)), page);
    }

    public Map<String, Object> release(UUID id, Actor actor) {
        var row = releaseRow(id);
        var warehouse = source(str(row, "warehouse_code"), actor, false);
        row.put("authority", warehouse.get("authority"));
        row.put("lines", lines(id));
        row.put("itemChecks", queries.findWarehouseLoadCheck(id));
        return row;
    }

    @Transactional
    public Map<String, Object> register(WarehouseDtos.Register request, Actor actor) {
        requireRole(actor, "ADMIN");
        identity(actor);
        String key = blank(request.externalKeyAlias())
                ? null
                : request.externalKeyAlias().trim();
        require(
                "EXTERNAL".equals(request.authority()) ? key != null : key == null,
                "Kho ngoài cần key alias; kho nội bộ không được gắn nguồn tồn thứ hai");
        queries.insertWarehouseRegistry(
                request.code(), request.ownerCustomerId().trim(), request.authority(), key, actor.username());
        return source(request.code(), actor, false);
    }

    @Transactional
    public Map<String, Object> receiveStock(String code, WarehouseDtos.StockReceipt request, Actor actor) {
        ops(actor);
        var warehouse = source(code, actor, true);
        internal(warehouse);
        String hash = hash(request);
        var old = event(code, "STOCK_RECEIPT", request.reference());
        if (old != null) {
            same(old, hash);
            return Map.of("eventId", old.get("id"), "replayed", true);
        }
        require(
                request.expiresOn() == null
                        || !request.expiresOn().isBefore(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))),
                "Không nhập lô đã hết hạn vào tồn khả dụng");
        String sku = code(request.skuCode()), lot = lot(request.lotCode()), unit = code(request.unitCode());
        var stock = findStock(code, sku, lot, unit);
        UUID stockId;
        if (stock == null) {
            stockId = UUID.randomUUID();
            queries.insertWarehouseBalance(stockId, code, sku, lot, unit, request.expiresOn());
        } else {
            stockId = UUID.fromString(str(stock, "id"));
            require(
                    Objects.equals(localDate(stock.get("expires_on")), request.expiresOn()),
                    "Lô đã có hạn dùng khác; không ghi đè nguồn lô");
        }
        UUID event = appendEvent(code, "STOCK_RECEIPT", request.reference(), hash, stockId, actor);
        change(stockId, request.quantity(), BigDecimal.ZERO, event, null);
        return Map.of("eventId", event, "stockId", stockId, "replayed", false);
    }

    @Transactional
    public Map<String, Object> allocate(String warehouseCode, WarehouseDtos.Release request, Actor actor) {
        ops(actor);
        return allocate(warehouseCode, request, actor, null, null, null, null);
    }

    @Transactional
    public Map<String, Object> importExternal(String warehouseCode, String raw, String signature, Actor actor) {
        read(actor);
        identity(actor);
        require(raw.length() <= 1_000_000, "Phiếu WMS vượt kích thước cho phép");
        var warehouse = source(warehouseCode, actor, false);
        require("EXTERNAL".equals(warehouse.get("authority")), "Kho nội bộ không nhận phiếu nguồn ngoài");
        verifySignature(warehouse, raw, signature);
        WarehouseDtos.ExternalRelease event;
        try {
            event = json.readValue(raw, WarehouseDtos.ExternalRelease.class);
        } catch (Exception e) {
            throw invalid("Nội dung phiếu xuất nguồn ngoài không hợp lệ");
        }
        var validator = Validation.buildDefaultValidatorFactory();
        try {
            require(
                    validator.getValidator().validate(event).isEmpty(),
                    "Thiếu trường bắt buộc trong phiếu xuất nguồn ngoài");
        } finally {
            validator.close();
        }
        require(warehouseCode.equals(event.warehouseCode()), "Chữ ký phải gắn đúng kho");
        require(!event.goodsIssuedAt().isAfter(Instant.now()), "Không nhận xác nhận xuất hàng tương lai");
        return allocate(warehouseCode, event.release(), actor, event, sha(raw), raw, signature);
    }

    private Map<String, Object> allocate(
            String code,
            WarehouseDtos.Release request,
            Actor actor,
            WarehouseDtos.ExternalRelease external,
            String signedHash,
            String signedDocument,
            String signature) {
        String payloadHash = external == null ? hash(request) : signedHash;
        var container = lockContainer(request.containerCode());
        var warehouse = source(code, actor, true);
        var existing = queries.lockWarehouseRelease(code, request.reference());
        if (!existing.isEmpty()) {
            require(
                    str(existing.get(0), "source_payload_hash").equals(payloadHash),
                    "Mã phiếu đã dùng với dữ liệu khác");
            return release(UUID.fromString(str(existing.get(0), "id")), actor);
        }
        mutableContainer(request.containerCode());
        require(
                (external != null) == "EXTERNAL".equals(warehouse.get("authority")),
                "Nguồn tồn không khớp cấu hình kho");
        require(
                request.shipmentId().toString().equals(str(container, "assigned_shipment_id")),
                "Vận đơn không khớp container");
        var shipment = queries.findShipment(request.shipmentId());
        require(shipment.size() == 1, "Không tìm thấy vận đơn");
        require(
                Objects.equals(str(warehouse, "owner_customer_id"), str(shipment.get(0), "customer_id")),
                "Kho và vận đơn phải cùng chủ hàng");
        require(
                Objects.equals(str(container, "assigned_shipment_code"), str(shipment.get(0), "shipment_code")),
                "Mã và ID vận đơn không khớp");
        require(request.expiresAt() == null || request.expiresAt().isAfter(Instant.now()), "Phiếu giữ hàng đã hết hạn");
        UUID releaseId = UUID.randomUUID();
        queries.insertWarehouseRelease(
                releaseId,
                code,
                request.reference().trim(),
                request.shipmentId(),
                request.containerCode().trim(),
                external == null ? null : external.sourceRevision(),
                external == null ? null : Timestamp.from(external.goodsIssuedAt()),
                payloadHash,
                external != null,
                request.expiresAt() == null ? null : Timestamp.from(request.expiresAt()),
                actor.username(),
                signedDocument,
                signature);
        UUID event = appendEvent(code, "ALLOCATE", request.reference(), payloadHash, releaseId, actor);
        Set<String> seen = new HashSet<>();
        for (var line : request.lines()) {
            String sku = code(line.skuCode()), lot = lot(line.lotCode()), unit = code(line.unitCode());
            require(
                    seen.add(line.manifestItemCode() + "|" + sku + "|" + lot + "|" + unit),
                    "Trùng dòng SKU/lô/đơn vị trong cùng kiện");
            var item = manifestItem(line.manifestItemCode(), container);
            UUID stockId = null;
            if (external == null) {
                var stock = findStock(code, sku, lot, unit);
                require(stock != null, "Chưa có đúng SKU/lô/đơn vị trong kho");
                LocalDate expiry = localDate(stock.get("expires_on"));
                require(
                        expiry == null || !expiry.isBefore(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))),
                        "Lô đã hết hạn");
                require(
                        decimal(stock, "on_hand")
                                        .subtract(decimal(stock, "allocated"))
                                        .compareTo(line.quantity())
                                >= 0,
                        "Không đủ tồn khả dụng");
                stockId = UUID.fromString(str(stock, "id"));
            }
            UUID lineId = UUID.randomUUID();
            queries.insertWarehouseReleaseLine(
                    lineId, releaseId, item.get("id"), stockId, sku, lot, unit, line.quantity());
            if (stockId != null) change(stockId, BigDecimal.ZERO, line.quantity(), event, lineId);
        }
        return release(releaseId, actor);
    }

    @Transactional
    public Map<String, Object> load(UUID id, WarehouseDtos.Load request, Actor actor) {
        ops(actor);
        var initial = releaseRow(id);
        var container = lockContainer(str(initial, "container_code"));
        var warehouse = source(str(initial, "warehouse_code"), actor, true);
        var row = releaseForUpdate(id);
        String code = str(warehouse, "code"), hash = hash(request);
        var old = event(code, "LOAD", request.reference());
        if (old != null) {
            same(old, hash);
            require(id.toString().equals(str(old, "result_id")), "Tham chiếu đã dùng cho phiếu khác");
            return release(id, actor);
        }
        mutableContainer(str(initial, "container_code"));
        require("ALLOCATED".equals(row.get("state")), "Chỉ kiểm đếm phiếu đang giữ hàng");
        notExpired(row);
        require(
                !actor.username().equalsIgnoreCase(str(row, "created_by")),
                "Người lập phiếu không tự xác nhận kiểm đếm/bốc hàng");
        var lines = lines(id);
        Map<String, BigDecimal> supplied = new HashMap<>();
        for (var l : request.lines())
            require(supplied.put(l.lineId().toString(), l.quantity()) == null, "Trùng dòng kiểm đếm");
        require(supplied.size() == lines.size(), "Cần kiểm đếm đủ các dòng SKU");
        Set<String> itemIds = new HashSet<>();
        for (var line : lines) {
            require(
                    supplied.containsKey(str(line, "id"))
                            && decimal(line, "quantity").compareTo(supplied.get(str(line, "id"))) == 0,
                    "Lượng bốc phải khớp phiếu; thiếu hàng cần điều chỉnh phiếu trước");
            itemIds.add(str(line, "manifest_item_id"));
        }
        Set<String> checked = new HashSet<>();
        for (var check : request.items()) {
            var item = manifestItem(check.manifestItemCode(), container);
            String itemId = str(item, "id");
            require(itemIds.contains(itemId) && checked.add(itemId), "Kiện kiểm đếm không thuộc phiếu hoặc bị trùng");
            require(
                    ((Number) item.get("parcel_count")).intValue() == check.parcelCount()
                            && decimal(item, "weight_kg").compareTo(check.weightKg()) == 0,
                    "Số kiện hoặc cân thực không khớp manifest; cập nhật khai báo và kiểm lại");
            var other = queries.countWarehouseLoadCheck(itemId);
            require(other != null && other == 0, "Kiện đã được xác nhận bốc trên phiếu khác");
            queries.insertWarehouseLoadCheck(id, itemId, check.parcelCount(), check.weightKg());
        }
        require(checked.equals(itemIds), "Cần số kiện/cân thực của toàn bộ kiện trên phiếu");
        queries.updateWarehouseReleaseLine(id);
        queries.updateWarehouseRelease(actor.username(), request.evidenceReference(), id);
        appendEvent(code, "LOAD", request.reference(), hash, id, actor, request.evidenceReference());
        return release(id, actor);
    }

    @Transactional
    public Map<String, Object> cancel(UUID id, WarehouseDtos.Cancel request, Actor actor) {
        ops(actor);
        var first = releaseRow(id);
        lockContainer(str(first, "container_code"));
        var w = source(str(first, "warehouse_code"), actor, true);
        internal(w);
        var row = releaseForUpdate(id);
        String code = str(w, "code"), hash = hash(request);
        var prior = event(code, "CANCEL", request.reference());
        if (prior != null) {
            same(prior, hash);
            require(id.toString().equals(str(prior, "result_id")), "Tham chiếu phiếu khác");
            return release(id, actor);
        }
        mutableContainer(str(first, "container_code"));
        require(
                Set.of("ALLOCATED", "LOADED").contains(str(row, "state")),
                "Không hủy hàng đã xuất; cần xác nhận nhập trả thực tế");
        UUID event = appendEvent(code, "CANCEL", request.reference(), hash, id, actor, request.evidenceReference());
        for (var l : lines(id))
            change(
                    UUID.fromString(str(l, "stock_id")),
                    BigDecimal.ZERO,
                    decimal(l, "quantity").negate(),
                    event,
                    UUID.fromString(str(l, "id")));
        queries.updateWarehouseReleaseForCancel(id);
        return release(id, actor);
    }

    @Transactional
    public Map<String, Object> returnStock(UUID id, WarehouseDtos.StockReturn request, Actor actor) {
        ops(actor);
        var first = releaseRow(id);
        lockContainer(str(first, "container_code"));
        var w = source(str(first, "warehouse_code"), actor, true);
        internal(w);
        var row = releaseForUpdate(id);
        String code = str(w, "code"), hash = hash(request);
        var prior = event(code, "RETURN", request.reference());
        if (prior != null) {
            same(prior, hash);
            require(id.toString().equals(str(prior, "result_id")), "Tham chiếu phiếu khác");
            return release(id, actor);
        }
        require(Set.of("ISSUED", "PARTIAL_RETURN").contains(str(row, "state")), "Chỉ nhập trả hàng đã xuất");
        require(
                !actor.username().equalsIgnoreCase(str(row, "created_by")),
                "Cần người nhận trả độc lập với người lập phiếu");
        Map<String, Map<String, Object>> lines =
                lines(id).stream().collect(Collectors.toMap(l -> str(l, "id"), l -> l));
        Set<UUID> seen = new HashSet<>();
        UUID event = appendEvent(code, "RETURN", request.reference(), hash, id, actor, request.evidenceReference());
        for (var check : request.lines()) {
            var l = lines.get(check.lineId().toString());
            require(l != null && seen.add(check.lineId()), "Dòng trả không thuộc phiếu hoặc trùng");
            require(
                    decimal(l, "quantity")
                                    .subtract(decimal(l, "returned_quantity"))
                                    .compareTo(check.quantity())
                            >= 0,
                    "Lượng trả vượt lượng đã xuất còn lại");
            change(UUID.fromString(str(l, "stock_id")), check.quantity(), BigDecimal.ZERO, event, check.lineId());
            queries.updateWarehouseReleaseLineForReturnStock(check.quantity(), check.lineId());
        }
        Integer outstanding = queries.countWarehouseReleaseLine(id);
        queries.updateWarehouseReleaseForReturnStock(
                outstanding != null && outstanding == 0 ? "RETURNED" : "PARTIAL_RETURN", id);
        return release(id, actor);
    }

    /** Called under the same container lock/transaction as the control-stage confirmation. */
    public String assertPrepared(Container container, List<ContainerCargoManifestItem> items) {
        require(!items.isEmpty(), "Manifest hiện hành rỗng");
        BigDecimal shipmentWeight = queries.findShipmentForAssertPrepared(container.getAssignedShipmentId());
        BigDecimal manifestWeight = queries.findContainerCargoManifestItem(container.getAssignedShipmentId());
        require(
                shipmentWeight != null
                        && manifestWeight != null
                        && shipmentWeight.subtract(manifestWeight).abs().compareTo(new BigDecimal("5")) <= 0,
                "Tổng manifest các container không khớp khối lượng vận đơn (sai số khai báo tối đa 5 kg)");
        List<Map<String, Object>> proof = new ArrayList<>();
        for (var item : items) {
            var checks = queries.findWarehouseLoadCheckForAssertPrepared(
                    item.getId(), container.getContainerCode(), container.getAssignedShipmentId());
            require(
                    checks.size() == 1,
                    "Mỗi kiện cần đúng một phiếu nguồn kho đã được kiểm đếm độc lập: " + item.getItemCode());
            var check = checks.get(0);
            notExpired(check);
            require(
                    ((Number) check.get("parcel_count")).intValue() == item.getParcelCount()
                            && decimal(check, "weight_kg").compareTo(BigDecimal.valueOf(item.getWeightKg())) == 0,
                    "Manifest thay đổi sau khi kiểm đếm; cần lập lại phiếu");
            require(
                    !"EXTERNAL".equals(check.get("authority")) || Boolean.TRUE.equals(check.get("signature_verified")),
                    "Chưa xác thực phiếu xuất WMS");
            var entry = new TreeMap<String, Object>();
            entry.put("item", item.getItemCode());
            entry.put("count", item.getParcelCount());
            entry.put("weight", item.getWeightKg());
            entry.put("release", check.get("release_id"));
            entry.put("sourceHash", check.get("source_payload_hash"));
            proof.add(entry);
        }
        proof.sort(Comparator.comparing(v -> v.get("item").toString()));
        return hash(proof);
    }

    @Transactional
    public void issueForDeparture(Container container, String actor) {
        var rows = queries.lockWarehouseReleaseForIssueForDeparture(
                container.getContainerCode(), container.getAssignedShipmentId());
        require(!rows.isEmpty(), "Không có phiếu đã bốc hàng để xuất");
        for (var r : rows) {
            String code = str(r, "warehouse_code");
            var w = source(code, new Actor(actor, "ROLE_OPERATOR", null), true);
            notExpired(r);
            UUID id = UUID.fromString(str(r, "id"));
            UUID event = appendEvent(
                    code,
                    "ISSUE",
                    id.toString(),
                    str(r, "source_payload_hash"),
                    id,
                    new Actor(actor, "ROLE_OPERATOR", null));
            if ("INTERNAL".equals(w.get("authority")))
                for (var l : lines(id))
                    change(
                            UUID.fromString(str(l, "stock_id")),
                            decimal(l, "quantity").negate(),
                            decimal(l, "quantity").negate(),
                            event,
                            UUID.fromString(str(l, "id")));
            else require(Boolean.TRUE.equals(r.get("signature_verified")), "Chưa xác thực phiếu xuất WMS");
            queries.updateWarehouseReleaseForIssueForDeparture(id);
        }
    }

    @Transactional
    public Map<String, Object> confirmReceipt(String containerCode, WarehouseDtos.Receipt request, Actor actor) {
        requireRole(actor, "ADMIN", "OPERATOR", "DISPATCHER", "HUB_MANAGER");
        identity(actor);
        if (!hasRole(actor, "ADMIN") && !blank(actor.hubCode()))
            require(request.hubCode().equals(actor.hubCode()), "Chỉ nhận hàng tại hub được phân công");
        if (!hasRole(actor, "ADMIN", "OPERATOR", "DISPATCHER"))
            require(!blank(actor.hubCode()), "Thiếu hub được phân công");
        var c = lockContainer(containerCode);
        require(
                Objects.equals(str(c, "assigned_shipment_code"), request.shipmentCode()),
                "Không nhận manifest vận đơn cũ");
        require(Set.of("IN_TRANSIT", "DELIVERED").contains(str(c, "status")), "Container chưa xuất bến");
        var items = queries.findContainerCargoManifestItemForConfirmReceipt(containerCode, request.shipmentCode());
        require(!items.isEmpty(), "Không có kiện hiện hành");
        for (var item : items) {
            Integer count = queries.countWarehouseLoadCheckForConfirmReceipt(
                    item.get("id"), c.get("assigned_shipment_id"), containerCode);
            require(count != null && count == 1, "Kiện chưa có phiếu xuất kho đã kiểm đếm");
        }
        require(
                items.stream().allMatch(i -> request.hubCode().equals(i.get("hub_code"))),
                "Phiếu nhận phải đúng hub của toàn bộ kiện");
        require(
                !blank(str(c, "e_seal_number")) && Objects.equals(str(c, "e_seal_number"), request.sealNumber()),
                "Số niêm phong không khớp");
        require(
                items.stream()
                                        .mapToInt(i -> ((Number) i.get("parcel_count")).intValue())
                                        .sum()
                                == request.parcelCount()
                        && items.stream()
                                        .map(i -> decimal(i, "weight_kg"))
                                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                                        .compareTo(request.weightKg())
                                == 0,
                "Nhận thiếu/thừa kiện hoặc lệch cân; cần xử lý sai lệch trước");
        String fingerprint = hash(items.stream()
                .map(i -> List.of(i.get("id"), i.get("parcel_count"), i.get("weight_kg")))
                .toList());
        var existing = queries.findContainerManifestReceipt(containerCode, request.shipmentCode());
        if (!existing.isEmpty()) {
            var old = existing.get(0);
            require(
                    fingerprint.equals(str(old, "manifest_hash"))
                            && request.evidenceReference().equals(str(old, "evidence_reference"))
                            && actor.username().equals(str(old, "received_by")),
                    "Phiếu nhận đã chốt; không ghi đè bằng chứng");
            return old;
        }
        require(
                items.stream()
                        .allMatch(i -> Set.of("IN_CONTAINER", "SYNCED_TO_HUB").contains(str(i, "dispatch_status"))),
                "Kiện đã giao hoặc đang phân công; không xác nhận lại");
        UUID id = UUID.randomUUID();
        queries.insertContainerManifestReceipt(
                id,
                containerCode,
                request.shipmentCode(),
                request.hubCode(),
                request.parcelCount(),
                request.weightKg(),
                request.sealNumber(),
                request.evidenceReference(),
                actor.username(),
                fingerprint);
        queries.updateContainerCargoManifestItem(containerCode, request.shipmentCode());
        queries.updateWarehouseReleaseForConfirmReceipt(containerCode, c.get("assigned_shipment_id"));
        return queries.findContainerManifestReceiptForConfirmReceipt(id);
    }

    public Map<String, List<Map<String, Object>>> productsFor(List<UUID> itemIds) {
        if (itemIds.isEmpty()) return Map.of();
        var result = new HashMap<String, List<Map<String, Object>>>();
        var rows = queries.findWarehouseReleaseLine(
                Map.of("ids", itemIds.stream().map(UUID::toString).toList()));
        for (var row : rows)
            result.computeIfAbsent(str(row, "manifest_item_id"), k -> new ArrayList<>())
                    .add(row);
        return result;
    }

    public void assertManifestEditable(UUID itemId) {
        Integer count = queries.countWarehouseReleaseLineForAssertManifestEditable(itemId);
        require(count != null && count == 0, "Kiện có phiếu kho đang hiệu lực; cần hủy hoặc xử lý hoàn trả trước");
    }

    private Map<String, Object> source(String code, Actor actor, boolean lock) {
        read(actor);
        var rows = queries.lockWarehouseRegistry(code, lock);
        require(rows.size() == 1, "Không tìm thấy kho");
        var row = rows.get(0);
        String owner = ownerFilter(actor);
        if (!owner.isEmpty() && !owner.equals(str(row, "owner_customer_id")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Kho không thuộc doanh nghiệp của bạn");
        return row;
    }

    private String ownerFilter(Actor actor) {
        if (hasRole(actor, "ADMIN", "OPERATOR", "DISPATCHER")) return "";
        requireRole(actor, "CUSTOMER");
        if (blank(actor.customerId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Thiếu mã doanh nghiệp đã xác thực");
        return actor.customerId();
    }

    private void read(Actor actor) {
        identity(actor);
        if (!blank(actor.hubCode()) && !hasRole(actor, "ADMIN"))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Tài khoản hub chỉ được xác nhận nhận hàng tại hub được phân công");
        requireRole(actor, "ADMIN", "OPERATOR", "DISPATCHER", "CUSTOMER");
    }

    private void ops(Actor actor) {
        identity(actor);
        requireRole(actor, "ADMIN", "OPERATOR", "DISPATCHER");
    }

    private void identity(Actor actor) {
        if (actor == null || blank(actor.username()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Thiếu danh tính đã xác thực");
    }

    private void requireRole(Actor actor, String... roles) {
        if (!hasRole(actor, roles))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền thực hiện nghiệp vụ kho");
    }

    private boolean hasRole(Actor actor, String... roles) {
        return actor != null
                && actor.scope() != null
                && Arrays.stream(roles)
                        .anyMatch(
                                r -> Arrays.asList(actor.scope().split("\\s+")).contains("ROLE_" + r));
    }

    private void internal(Map<String, Object> w) {
        require(
                "INTERNAL".equals(w.get("authority")),
                "Nguồn tồn là WMS ngoài; không điều chỉnh tồn hoặc hoàn trả qua Verdant");
    }

    private Map<String, Object> releaseForUpdate(UUID id) {
        var rows = queries.lockWarehouseReleaseForReleaseForUpdate(id);
        require(rows.size() == 1, "Không tìm thấy phiếu kho");
        return rows.get(0);
    }

    private Map<String, Object> releaseRow(UUID id) {
        var rows = queries.findWarehouseReleaseForReleaseRow(id);
        require(rows.size() == 1, "Không tìm thấy phiếu kho");
        return rows.get(0);
    }

    private List<Map<String, Object>> lines(UUID id) {
        return queries.findWarehouseReleaseLineForLines(id);
    }

    private Map<String, Object> lockContainer(String code) {
        var rows = queries.lockContainer(code);
        require(rows.size() == 1, "Không tìm thấy container");
        return rows.get(0);
    }

    private Map<String, Object> mutableContainer(String code) {
        var c = lockContainer(code);
        require(
                Set.of("AVAILABLE", "ASSIGNED").contains(str(c, "status")),
                "Container đã xuất bến; không thay đổi phiếu hàng");
        Integer locked = queries.countContainerControlStage(code);
        require(locked != null && locked == 0, "Đã chốt chuẩn bị; không sửa phiếu hàng");
        return c;
    }

    private Map<String, Object> manifestItem(String code, Map<String, Object> c) {
        var rows = queries.findContainerCargoManifestItemForManifestItem(
                code, str(c, "container_code"), str(c, "assigned_shipment_code"));
        require(rows.size() == 1, "Kiện không thuộc manifest hiện hành");
        return rows.get(0);
    }

    private Map<String, Object> findStock(String code, String sku, String lot, String unit) {
        var rows = queries.lockWarehouseBalance(code, sku, lot, unit);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> event(String code, String kind, String reference) {
        var rows = queries.lockWarehouseEvent(code, kind, reference);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void same(Map<String, Object> event, String hash) {
        require(hash.equals(str(event, "request_hash")), "Mã yêu cầu đã dùng với dữ liệu khác");
    }

    private UUID appendEvent(String code, String kind, String reference, String hash, UUID result, Actor actor) {
        return appendEvent(code, kind, reference, hash, result, actor, null);
    }

    private UUID appendEvent(
            String code, String kind, String reference, String hash, UUID result, Actor actor, String evidence) {
        UUID id = UUID.randomUUID();
        String trace = tracer.currentSpan() == null
                ? null
                : tracer.currentSpan().context().traceId();
        queries.insertWarehouseEvent(id, code, kind, reference, hash, result, actor.username(), trace, evidence);
        return id;
    }

    private void change(UUID stock, BigDecimal hand, BigDecimal allocated, UUID event, UUID line) {
        int affected = queries.updateWarehouseBalance(hand, allocated, stock);
        require(affected == 1, "Không đủ tồn hoặc giữ hàng không còn hợp lệ");
        queries.insertWarehouseMovement(UUID.randomUUID(), event, stock, line, hand, allocated);
    }

    private void notExpired(Map<String, Object> row) {
        Object expiry = row.get("expires_at");
        Instant value = expiry instanceof Timestamp t
                ? t.toInstant()
                : expiry instanceof LocalDateTime t ? t.toInstant(ZoneOffset.UTC) : null;
        require(value == null || value.isAfter(Instant.now()), "Phiếu kho hết hạn; cần giải phóng và lập lại");
    }

    private void verifySignature(Map<String, Object> warehouse, String raw, String signature) {
        String secret = signingKeys.get(str(warehouse, "external_key_alias"));
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32)
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình khóa xác thực WMS hợp lệ cho kho này");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] supplied = HexFormat.of().parseHex(Objects.toString(signature, ""));
            if (!MessageDigest.isEqual(mac.doFinal(raw.getBytes(StandardCharsets.UTF_8)), supplied))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chữ ký phiếu WMS không hợp lệ");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chữ ký phiếu WMS không hợp lệ");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }

    private String hash(Object value) {
        try {
            return sha(json.writeValueAsString(value));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot fingerprint warehouse evidence", e);
        }
    }

    private String sha(String raw) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String code(String s) {
        require(!blank(s), "Thiếu mã SKU/đơn vị");
        return s.trim();
    }

    private String lot(String s) {
        return s == null ? "" : s.trim();
    }

    private LocalDate localDate(Object value) {
        return value instanceof Date d ? d.toLocalDate() : value instanceof LocalDate d ? d : null;
    }

    private static String str(Map<String, Object> row, String key) {
        return Objects.toString(row.get(key), null);
    }

    private static BigDecimal decimal(Map<String, Object> row, String key) {
        return new BigDecimal(row.get(key).toString());
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw invalid(message);
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
