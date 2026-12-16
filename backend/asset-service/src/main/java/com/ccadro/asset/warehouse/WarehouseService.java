package com.ccadro.asset.warehouse;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.tracing.Tracer;

@Service
@Transactional(readOnly = true)
public class WarehouseService {
    public record Actor(String username, String scope, String customerId, String hubCode) {
        public Actor(String username, String scope, String customerId) {
            this(username, scope, customerId, null);
        }
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Tracer tracer;
    private final Map<String, String> signingKeys;

    public WarehouseService(
            JdbcTemplate jdbc,
            ObjectMapper json,
            Tracer tracer,
            @Value("${ccadro.warehouse.external-signing-keys-json:{}}") String keys) {
        this.jdbc = jdbc;
        this.json = json;
        this.tracer = tracer;
        try {
            this.signingKeys =
                    json.readValue(keys, new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Invalid warehouse signing-key configuration");
        }
    }

    public PageResult<Map<String, Object>> warehouses(Actor actor, PageInput page) {
        read(actor);
        return JdbcPages.query(
                        jdbc,
                        "SELECT code,owner_customer_id,authority,external_key_alias,created_at FROM"
                                + " warehouse_registry WHERE (:owner='' OR owner_customer_id=:owner)",
                        "code",
                        Map.of("owner", ownerFilter(actor)),
                        page)
                .map(row -> {
                    row.put(
                            "externalVerificationConfigured",
                            signingKeys.containsKey(Objects.toString(row.get("external_key_alias"), "")));
                    return row;
                });
    }

    public PageResult<Map<String, Object>> balances(String code, Actor actor, PageInput page) {
        source(code, actor, false);
        return JdbcPages.query(
                jdbc,
                "SELECT b.*,b.on_hand-b.allocated AS available FROM warehouse_balance b WHERE"
                        + " warehouse_code=:code",
                "sku_code,lot_code,unit_code,id",
                Map.of("code", code),
                page);
    }

    public PageResult<Map<String, Object>> releases(Actor actor, PageInput page) {
        read(actor);
        return JdbcPages.query(
                jdbc,
                "SELECT r.*,w.authority FROM warehouse_release r JOIN warehouse_registry w ON"
                        + " w.code=r.warehouse_code WHERE (:owner='' OR w.owner_customer_id=:owner)",
                "created_at DESC,id DESC",
                Map.of("owner", ownerFilter(actor)),
                page);
    }

    public Map<String, Object> release(UUID id, Actor actor) {
        var row = releaseRow(id);
        var warehouse = source(str(row, "warehouse_code"), actor, false);
        row.put("authority", warehouse.get("authority"));
        row.put("lines", lines(id));
        row.put(
                "itemChecks",
                jdbc.queryForList(
                        "SELECT c.*,i.item_code FROM warehouse_load_check c JOIN container_cargo_manifest_item"
                                + " i ON i.id=c.manifest_item_id WHERE release_id=?",
                        id));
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
        jdbc.update(
                "INSERT INTO"
                        + " warehouse_registry(code,owner_customer_id,authority,external_key_alias,created_by)"
                        + " VALUES(?,?,?,?,?)",
                request.code(),
                request.ownerCustomerId().trim(),
                request.authority(),
                key,
                actor.username());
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
            jdbc.update(
                    "INSERT INTO warehouse_balance(id,warehouse_code,sku_code,lot_code,unit_code,expires_on)"
                            + " VALUES(?,?,?,?,?,?)",
                    stockId,
                    code,
                    sku,
                    lot,
                    unit,
                    request.expiresOn());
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
        var validator = jakarta.validation.Validation.buildDefaultValidatorFactory();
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
        var existing = jdbc.queryForList(
                "SELECT id,source_payload_hash FROM warehouse_release WHERE warehouse_code=? AND"
                        + " reference_code=? FOR UPDATE",
                code,
                request.reference());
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
        var shipment = jdbc.queryForList(
                "SELECT customer_id,shipment_code FROM shipment WHERE id=? AND NOT is_deleted FOR" + " UPDATE",
                request.shipmentId());
        require(shipment.size() == 1, "Không tìm thấy vận đơn");
        require(
                Objects.equals(str(warehouse, "owner_customer_id"), str(shipment.get(0), "customer_id")),
                "Kho và vận đơn phải cùng chủ hàng");
        require(
                Objects.equals(str(container, "assigned_shipment_code"), str(shipment.get(0), "shipment_code")),
                "Mã và ID vận đơn không khớp");
        require(request.expiresAt() == null || request.expiresAt().isAfter(Instant.now()), "Phiếu giữ hàng đã hết hạn");
        UUID releaseId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " warehouse_release(id,warehouse_code,reference_code,shipment_id,container_code,state,source_revision,source_issued_at,source_payload_hash,signature_verified,expires_at,created_by,source_document,source_signature)"
                        + " VALUES(?,?,?,?,?,'ALLOCATED',?,?,?,?,?,?,?,?)",
                releaseId,
                code,
                request.reference().trim(),
                request.shipmentId(),
                request.containerCode().trim(),
                external == null ? null : external.sourceRevision(),
                external == null ? null : java.sql.Timestamp.from(external.goodsIssuedAt()),
                payloadHash,
                external != null,
                request.expiresAt() == null ? null : java.sql.Timestamp.from(request.expiresAt()),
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
            jdbc.update(
                    "INSERT INTO"
                            + " warehouse_release_line(id,release_id,manifest_item_id,stock_id,sku_code,lot_code,unit_code,quantity)"
                            + " VALUES(?,?,?,?,?,?,?,?)",
                    lineId,
                    releaseId,
                    item.get("id"),
                    stockId,
                    sku,
                    lot,
                    unit,
                    line.quantity());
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
            var other = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM warehouse_load_check c JOIN warehouse_release r ON"
                            + " r.id=c.release_id WHERE c.manifest_item_id=? AND r.state"
                            + " IN('LOADED','ISSUED','PARTIAL_RETURN')",
                    Integer.class,
                    itemId);
            require(other != null && other == 0, "Kiện đã được xác nhận bốc trên phiếu khác");
            jdbc.update(
                    "INSERT INTO warehouse_load_check(release_id,manifest_item_id,parcel_count,weight_kg)"
                            + " VALUES(?,?,?,?)",
                    id,
                    itemId,
                    check.parcelCount(),
                    check.weightKg());
        }
        require(checked.equals(itemIds), "Cần số kiện/cân thực của toàn bộ kiện trên phiếu");
        jdbc.update("UPDATE warehouse_release_line SET loaded_quantity=quantity WHERE release_id=?", id);
        jdbc.update(
                "UPDATE warehouse_release SET state='LOADED',loaded_by=?,load_reference=?,loaded_at=NOW(6)"
                        + " WHERE id=?",
                actor.username(),
                request.evidenceReference(),
                id);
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
        jdbc.update("UPDATE warehouse_release SET state='CANCELLED' WHERE id=?", id);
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
            jdbc.update(
                    "UPDATE warehouse_release_line SET returned_quantity=returned_quantity+? WHERE id=?",
                    check.quantity(),
                    check.lineId());
        }
        Integer outstanding = jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_release_line WHERE release_id=? AND" + " returned_quantity<quantity",
                Integer.class,
                id);
        jdbc.update(
                "UPDATE warehouse_release SET state=? WHERE id=?",
                outstanding != null && outstanding == 0 ? "RETURNED" : "PARTIAL_RETURN",
                id);
        return release(id, actor);
    }

    /** Called under the same container lock/transaction as the control-stage confirmation. */
    public String assertPrepared(
            com.ccadro.asset.entity.Container container,
            List<com.ccadro.asset.entity.ContainerCargoManifestItem> items) {
        require(!items.isEmpty(), "Manifest hiện hành rỗng");
        BigDecimal shipmentWeight = jdbc.queryForObject(
                "SELECT cargo_weight_tons*1000 FROM shipment WHERE id=? AND NOT is_deleted",
                BigDecimal.class,
                container.getAssignedShipmentId());
        BigDecimal manifestWeight = jdbc.queryForObject(
                "SELECT COALESCE(SUM(i.weight_kg),0) FROM container_cargo_manifest_item i JOIN"
                        + " container c ON c.container_code=i.container_code AND"
                        + " c.assigned_shipment_code=i.shipment_code WHERE c.assigned_shipment_id=? AND NOT"
                        + " c.is_deleted AND NOT i.is_deleted",
                BigDecimal.class,
                container.getAssignedShipmentId());
        require(
                shipmentWeight != null
                        && manifestWeight != null
                        && shipmentWeight.subtract(manifestWeight).abs().compareTo(new BigDecimal("5")) <= 0,
                "Tổng manifest các container không khớp khối lượng vận đơn (sai số khai báo tối đa 5 kg)");
        List<Map<String, Object>> proof = new ArrayList<>();
        for (var item : items) {
            var checks = jdbc.queryForList(
                    "SELECT c.*,r.id AS"
                            + " release_id,r.state,r.expires_at,r.signature_verified,w.authority,r.source_payload_hash"
                            + " FROM warehouse_load_check c JOIN warehouse_release r ON r.id=c.release_id"
                            + " JOIN warehouse_registry w ON w.code=r.warehouse_code WHERE"
                            + " c.manifest_item_id=? AND r.container_code=? AND r.shipment_id=? AND r.state"
                            + " IN('LOADED','ISSUED') ORDER BY r.id",
                    item.getId(),
                    container.getContainerCode(),
                    container.getAssignedShipmentId());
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
    public void issueForDeparture(com.ccadro.asset.entity.Container container, String actor) {
        var rows = jdbc.queryForList(
                "SELECT * FROM warehouse_release WHERE container_code=? AND shipment_id=? AND"
                        + " state='LOADED' ORDER BY warehouse_code,id FOR UPDATE",
                container.getContainerCode(),
                container.getAssignedShipmentId());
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
            jdbc.update(
                    "UPDATE warehouse_release SET state='ISSUED',issued_at=NOW(6) WHERE id=? AND" + " state='LOADED'",
                    id);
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
        var items = jdbc.queryForList(
                "SELECT * FROM container_cargo_manifest_item WHERE container_code=? AND shipment_code=?"
                        + " AND NOT is_deleted ORDER BY item_code",
                containerCode,
                request.shipmentCode());
        require(!items.isEmpty(), "Không có kiện hiện hành");
        for (var item : items) {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM warehouse_load_check c JOIN warehouse_release r ON"
                            + " r.id=c.release_id WHERE c.manifest_item_id=? AND r.shipment_id=? AND"
                            + " r.container_code=? AND r.state='ISSUED'",
                    Integer.class,
                    item.get("id"),
                    c.get("assigned_shipment_id"),
                    containerCode);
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
        var existing = jdbc.queryForList(
                "SELECT * FROM container_manifest_receipt WHERE container_code=? AND shipment_code=?",
                containerCode,
                request.shipmentCode());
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
        jdbc.update(
                "INSERT INTO"
                        + " container_manifest_receipt(id,container_code,shipment_code,hub_code,parcel_count,weight_kg,seal_number,evidence_reference,received_by,manifest_hash)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?)",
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
        jdbc.update(
                "UPDATE container_cargo_manifest_item SET dispatch_status='AT_HUB',updated_at=NOW(6) WHERE"
                        + " container_code=? AND shipment_code=? AND NOT is_deleted",
                containerCode,
                request.shipmentCode());
        jdbc.update(
                "UPDATE warehouse_release SET handed_over_at=NOW(6) WHERE container_code=? AND"
                        + " shipment_id=? AND state='ISSUED' AND handed_over_at IS NULL",
                containerCode,
                c.get("assigned_shipment_id"));
        return jdbc.queryForMap("SELECT * FROM container_manifest_receipt WHERE id=?", id);
    }

    public Map<String, List<Map<String, Object>>> productsFor(List<UUID> itemIds) {
        if (itemIds.isEmpty()) return Map.of();
        var result = new HashMap<String, List<Map<String, Object>>>();
        var rows = new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)
                .queryForList(
                        "SELECT l.manifest_item_id,l.sku_code AS skuCode,l.lot_code AS"
                                + " lotNumber,l.unit_code AS unit,l.quantity,r.warehouse_code AS"
                                + " warehouseCode,r.reference_code AS sourceReference,r.state AS"
                                + " releaseState,w.authority FROM warehouse_release_line l JOIN"
                                + " warehouse_release r ON r.id=l.release_id JOIN warehouse_registry w ON"
                                + " w.code=r.warehouse_code WHERE l.manifest_item_id IN (:ids) AND r.state NOT"
                                + " IN('CANCELLED','RETURNED') ORDER BY l.sku_code,l.lot_code,l.id",
                        Map.of("ids", itemIds.stream().map(UUID::toString).toList()));
        for (var row : rows)
            result.computeIfAbsent(str(row, "manifest_item_id"), k -> new ArrayList<>())
                    .add(row);
        return result;
    }

    public void assertManifestEditable(UUID itemId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM warehouse_release_line l JOIN warehouse_release r ON"
                        + " r.id=l.release_id WHERE l.manifest_item_id=? AND r.state"
                        + " IN('ALLOCATED','LOADED','ISSUED','PARTIAL_RETURN')",
                Integer.class,
                itemId);
        require(count != null && count == 0, "Kiện có phiếu kho đang hiệu lực; cần hủy hoặc xử lý hoàn trả trước");
    }

    private Map<String, Object> source(String code, Actor actor, boolean lock) {
        read(actor);
        var rows =
                jdbc.queryForList("SELECT * FROM warehouse_registry WHERE code=?" + (lock ? " FOR UPDATE" : ""), code);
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
        var rows = jdbc.queryForList("SELECT * FROM warehouse_release WHERE id=? FOR UPDATE", id);
        require(rows.size() == 1, "Không tìm thấy phiếu kho");
        return rows.get(0);
    }

    private Map<String, Object> releaseRow(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM warehouse_release WHERE id=?", id);
        require(rows.size() == 1, "Không tìm thấy phiếu kho");
        return rows.get(0);
    }

    private List<Map<String, Object>> lines(UUID id) {
        return jdbc.queryForList(
                "SELECT l.*,i.item_code FROM warehouse_release_line l JOIN container_cargo_manifest_item i"
                        + " ON i.id=l.manifest_item_id WHERE release_id=? ORDER BY l.id",
                id);
    }

    private Map<String, Object> lockContainer(String code) {
        var rows =
                jdbc.queryForList("SELECT * FROM container WHERE container_code=? AND NOT is_deleted FOR UPDATE", code);
        require(rows.size() == 1, "Không tìm thấy container");
        return rows.get(0);
    }

    private Map<String, Object> mutableContainer(String code) {
        var c = lockContainer(code);
        require(
                Set.of("AVAILABLE", "ASSIGNED").contains(str(c, "status")),
                "Container đã xuất bến; không thay đổi phiếu hàng");
        Integer locked = jdbc.queryForObject(
                "SELECT COUNT(*) FROM container_control_stage s JOIN container_control_round r ON"
                        + " r.id=s.round_id WHERE r.container_code=? AND s.stage='PREPARATION' AND"
                        + " r.round_number=(SELECT MAX(x.round_number) FROM container_control_round x WHERE"
                        + " x.container_code=?)",
                Integer.class,
                code,
                code);
        require(locked != null && locked == 0, "Đã chốt chuẩn bị; không sửa phiếu hàng");
        return c;
    }

    private Map<String, Object> manifestItem(String code, Map<String, Object> c) {
        var rows = jdbc.queryForList(
                "SELECT * FROM container_cargo_manifest_item WHERE item_code=? AND container_code=? AND"
                        + " shipment_code=? AND NOT is_deleted",
                code,
                str(c, "container_code"),
                str(c, "assigned_shipment_code"));
        require(rows.size() == 1, "Kiện không thuộc manifest hiện hành");
        return rows.get(0);
    }

    private Map<String, Object> findStock(String code, String sku, String lot, String unit) {
        var rows = jdbc.queryForList(
                "SELECT * FROM warehouse_balance WHERE warehouse_code=? AND sku_code=? AND lot_code=?"
                        + " AND unit_code=? FOR UPDATE",
                code,
                sku,
                lot,
                unit);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> event(String code, String kind, String reference) {
        var rows = jdbc.queryForList(
                "SELECT * FROM warehouse_event WHERE warehouse_code=? AND kind=? AND reference_code=?" + " FOR UPDATE",
                code,
                kind,
                reference);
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
        jdbc.update(
                "INSERT INTO"
                        + " warehouse_event(id,warehouse_code,kind,reference_code,request_hash,result_id,actor,trace_id,evidence_reference)"
                        + " VALUES(?,?,?,?,?,?,?,?,?)",
                id,
                code,
                kind,
                reference,
                hash,
                result,
                actor.username(),
                trace,
                evidence);
        return id;
    }

    private void change(UUID stock, BigDecimal hand, BigDecimal allocated, UUID event, UUID line) {
        int affected = jdbc.update(
                "UPDATE warehouse_balance SET on_hand=on_hand+?,allocated=allocated+? WHERE id=? AND"
                        + " on_hand+?>=0 AND allocated+?>=0 AND allocated+?<=on_hand+?",
                hand,
                allocated,
                stock,
                hand,
                allocated,
                allocated,
                hand);
        require(affected == 1, "Không đủ tồn hoặc giữ hàng không còn hợp lệ");
        jdbc.update(
                "INSERT INTO"
                        + " warehouse_movement(id,event_id,stock_id,release_line_id,on_hand_delta,allocated_delta)"
                        + " VALUES(?,?,?,?,?,?)",
                UUID.randomUUID(),
                event,
                stock,
                line,
                hand,
                allocated);
    }

    private void notExpired(Map<String, Object> row) {
        Object expiry = row.get("expires_at");
        Instant value = expiry instanceof java.sql.Timestamp t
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
        } catch (java.security.GeneralSecurityException e) {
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
        } catch (java.security.NoSuchAlgorithmException e) {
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
        return value instanceof java.sql.Date d ? d.toLocalDate() : value instanceof LocalDate d ? d : null;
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
