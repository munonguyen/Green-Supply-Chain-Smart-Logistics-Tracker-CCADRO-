package com.ccadro.asset.warehouse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.ContainerCargoManifestItem;
import com.ccadro.asset.repository.custom.WarehouseRepositoryCustomImpl;
import com.ccadro.database.MySqlDataSource;
import com.ccadro.pagination.PageInput;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.tracing.Tracer;

/**
 * Executes the production service, transaction advice, SQL constraints and locks against MySQL 8.4.
 */
@EnabledIfEnvironmentVariable(named = "WAREHOUSE_TEST_URL", matches = ".*warehouse_fix_.*")
class WarehouseIntegrityIntegrationTest {
    static AnnotationConfigApplicationContext context;
    static WarehouseService service;
    static JdbcTemplate jdbc;
    static final WarehouseService.Actor MAKER = new WarehouseService.Actor("maker", "ROLE_OPERATOR", null),
            CHECKER = new WarehouseService.Actor("checker", "ROLE_OPERATOR", null),
            ADMIN = new WarehouseService.Actor("admin", "ROLE_ADMIN", null);
    static final String KEY = "test-only-key-32-characters-minimum-000000";
    String warehouse, container, item, shipmentCode;
    UUID shipment, itemId;

    @Configuration
    @EnableTransactionManagement
    static class Config {
        @Bean
        DataSource dataSource() {
            return new MySqlDataSource(new DriverManagerDataSource(
                    System.getenv("WAREHOUSE_TEST_URL"),
                    System.getenv("WAREHOUSE_TEST_USER"),
                    System.getenv("WAREHOUSE_TEST_PASSWORD")));
        }

        @Bean
        JdbcTemplate jdbc(DataSource ds) {
            return new JdbcTemplate(ds);
        }

        @Bean
        PlatformTransactionManager transactions(DataSource ds) {
            return new DataSourceTransactionManager(ds);
        }

        @Bean
        ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        WarehouseService warehouse(JdbcTemplate jdbc, ObjectMapper json) {
            return new WarehouseService(
                    new WarehouseRepositoryCustomImpl(jdbc), json, mock(Tracer.class), "{\"qa\":\"" + KEY + "\"}");
        }
    }

    @BeforeAll
    static void open() {
        context = new AnnotationConfigApplicationContext(Config.class);
        service = context.getBean(WarehouseService.class);
        jdbc = context.getBean(JdbcTemplate.class);
    }

    @AfterAll
    static void close() {
        if (context != null) context.close();
    }

    @BeforeEach
    void fixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        warehouse = "W-" + suffix;
        container = "C-" + suffix;
        item = "I-" + suffix;
        shipmentCode = "S-" + suffix;
        shipment = UUID.randomUUID();
        itemId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " shipment(id,shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons)"
                        + " VALUES(?,?,?,'Origin',ST_GeomFromText('POINT(106"
                        + " 10)',4326,'axis-order=long-lat'),'Destination',ST_GeomFromText('POINT(106.1"
                        + " 10.1)',4326,'axis-order=long-lat'),0.1)",
                shipment,
                shipmentCode,
                "OWNER");
        jdbc.update(
                "INSERT INTO"
                        + " container(id,container_code,container_type,tare_weight_tons,max_payload_tons,status,assigned_shipment_id,assigned_shipment_code,e_seal_number)"
                        + " VALUES(?,?,'DRY_20FT',2,20,'ASSIGNED',?,?,'SEAL-QA')",
                UUID.randomUUID(),
                container,
                shipment,
                shipmentCode);
        jdbc.update(
                "INSERT INTO"
                        + " container_cargo_manifest_item(id,item_code,container_code,shipment_code,hub_code,cargo_name,cargo_category,consignee_name,consignee_phone,delivery_address,delivery_zone_name,delivery_lat,delivery_lng,weight_kg,parcel_count,sla_window)"
                        + " VALUES(?,?,?,?,"
                        + " 'HUB-QA','Cargo','FMCG_DRY','Recipient','0900000000','Address','Zone',10,106,100,10,'09:00-17:00')",
                itemId,
                item,
                container,
                shipmentCode);
        service.register(new WarehouseDtos.Register(warehouse, "OWNER", "INTERNAL", null), ADMIN);
    }

    WarehouseDtos.StockReceipt receipt(String reference, int qty) {
        return new WarehouseDtos.StockReceipt(reference, "SKU-1", "LOT-1", "BOX", BigDecimal.valueOf(qty), null);
    }

    WarehouseDtos.Release request(String reference, int qty) {
        return new WarehouseDtos.Release(
                reference,
                shipment,
                container,
                null,
                List.of(new WarehouseDtos.Line(item, "SKU-1", "LOT-1", "BOX", BigDecimal.valueOf(qty))));
    }

    UUID allocate(String reference, int qty) {
        return UUID.fromString(service.allocate(warehouse, request(reference, qty), MAKER)
                .get("id")
                .toString());
    }

    WarehouseDtos.Load loadRequest(UUID id) {
        var row = service.release(id, CHECKER);
        var line = ((List<Map<String, Object>>) row.get("lines")).get(0);
        return new WarehouseDtos.Load(
                "load-" + id,
                "qa://signed-scale-ticket/" + id,
                List.of(new WarehouseDtos.LoadedLine(
                        UUID.fromString(line.get("id").toString()),
                        new BigDecimal(line.get("quantity").toString()))),
                List.of(new WarehouseDtos.ItemCount(item, 10, BigDecimal.valueOf(100))));
    }

    BigDecimal balance(String column) {
        return jdbc.queryForObject(
                "SELECT " + column + " FROM warehouse_balance WHERE warehouse_code=?", BigDecimal.class, warehouse);
    }

    Container c() {
        return Container.builder()
                .containerCode(container)
                .assignedShipmentId(shipment)
                .assignedShipmentCode(shipmentCode)
                .build();
    }

    List<ContainerCargoManifestItem> items() {
        return List.of(ContainerCargoManifestItem.builder()
                .id(itemId)
                .itemCode(item)
                .parcelCount(10)
                .weightKg(100.0)
                .build());
    }

    @Test
    void stockReceiptReplayIsIdempotentAndConflictingPayloadCannotOverwrite() {
        service.receiveStock(warehouse, receipt("IN-1", 120), MAKER);
        service.receiveStock(warehouse, receipt("IN-1", 120), MAKER);
        assertEquals(0, BigDecimal.valueOf(120).compareTo(balance("on_hand")));
        assertThrows(ResponseStatusException.class, () -> service.receiveStock(warehouse, receipt("IN-1", 121), MAKER));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM warehouse_event WHERE warehouse_code=?", Integer.class, warehouse));
    }

    @Test
    void independentLoadDepartureAndPhysicalReturnMaintainLedger() {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        UUID id = allocate("OUT", 80);
        assertEquals(0, BigDecimal.valueOf(80).compareTo(balance("allocated")));
        assertThrows(ResponseStatusException.class, () -> service.load(id, loadRequest(id), MAKER));
        service.load(id, loadRequest(id), CHECKER);
        assertNotNull(service.assertPrepared(c(), items()));
        service.issueForDeparture(c(), "checker");
        assertDoesNotThrow(() -> service.load(id, loadRequest(id), CHECKER));
        assertEquals(0, BigDecimal.valueOf(40).compareTo(balance("on_hand")));
        assertEquals(0, BigDecimal.ZERO.compareTo(balance("allocated")));
        assertThrows(ResponseStatusException.class, () -> service.issueForDeparture(c(), "checker"));
        UUID line = UUID.fromString(
                ((List<Map<String, Object>>) service.release(id, CHECKER).get("lines"))
                        .get(0)
                        .get("id")
                        .toString());
        var back = new WarehouseDtos.StockReturn(
                "BACK-1",
                "qa://return-inspection/123",
                List.of(new WarehouseDtos.ReturnLine(line, BigDecimal.valueOf(20))));
        service.returnStock(id, back, CHECKER);
        service.returnStock(id, back, CHECKER);
        assertEquals("PARTIAL_RETURN", service.release(id, CHECKER).get("state"));
        assertEquals(0, BigDecimal.valueOf(60).compareTo(balance("on_hand")));
        assertThrows(
                ResponseStatusException.class,
                () -> service.returnStock(
                        id,
                        new WarehouseDtos.StockReturn(
                                "BACK-2",
                                "qa://return-inspection/456",
                                List.of(new WarehouseDtos.ReturnLine(line, BigDecimal.valueOf(70)))),
                        CHECKER));
    }

    @Test
    void failedAllocationRollsBackReleaseLedgerAndStock() {
        service.receiveStock(warehouse, receipt("IN", 10), MAKER);
        assertThrows(ResponseStatusException.class, () -> allocate("TOO-MUCH", 11));
        assertEquals(
                0,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM warehouse_release WHERE warehouse_code=?", Integer.class, warehouse));
        assertEquals(0, BigDecimal.ZERO.compareTo(balance("allocated")));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM warehouse_event WHERE warehouse_code=?", Integer.class, warehouse));
    }

    @Test
    void twoConcurrentAllocationsCannotSpendSameAvailability() throws Exception {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                final int n = i;
                futures.add(pool.submit(() -> {
                    ready.await();
                    try {
                        allocate("OUT-" + n, 80);
                        return true;
                    } catch (ResponseStatusException ex) {
                        return false;
                    }
                }));
            }
            ready.countDown();
            int winners = 0;
            for (var f : futures) if (f.get(15, TimeUnit.SECONDS)) winners++;
            assertEquals(1, winners);
            assertEquals(0, BigDecimal.valueOf(80).compareTo(balance("allocated")));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void cancellationReleasesReservationWithoutCreatingStock() {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        UUID id = allocate("OUT", 80);
        var request = new WarehouseDtos.Cancel("CANCEL-1", "qa://cancel-approval/123");
        service.cancel(id, request, CHECKER);
        service.cancel(id, request, CHECKER);
        assertEquals(0, BigDecimal.ZERO.compareTo(balance("allocated")));
        assertEquals(0, BigDecimal.valueOf(120).compareTo(balance("on_hand")));
        assertEquals("CANCELLED", service.release(id, CHECKER).get("state"));
    }

    @Test
    void warehouseAuthorityAndAuditCannotBeOverwritten() {
        assertThrows(
                Exception.class,
                () -> jdbc.update(
                        "UPDATE warehouse_registry SET authority='EXTERNAL',external_key_alias='qa' WHERE" + " code=?",
                        warehouse));
        service.receiveStock(warehouse, receipt("IN", 10), MAKER);
        assertThrows(
                Exception.class, () -> jdbc.update("DELETE FROM warehouse_event WHERE warehouse_code=?", warehouse));
        assertThrows(
                ResponseStatusException.class,
                () -> service.balances(
                        warehouse, new WarehouseService.Actor("customer", "ROLE_CUSTOMER", "OTHER"), new PageInput()));
    }

    @Test
    void externalSignatureScopeAndReplayAreCheckedWithoutLocalStockMutation() throws Exception {
        String external = warehouse + "-EXT";
        service.register(new WarehouseDtos.Register(external, "OWNER", "EXTERNAL", "qa"), ADMIN);
        var event = new WarehouseDtos.ExternalRelease(
                external, "rev-1", Instant.now().minusSeconds(10), request("WMS-OUT-1", 10));
        String raw = context.getBean(ObjectMapper.class).writeValueAsString(event);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal(raw.getBytes(StandardCharsets.UTF_8)));
        assertThrows(
                ResponseStatusException.class, () -> service.importExternal(external, raw, "00".repeat(32), MAKER));
        var first = service.importExternal(external, raw, signature, MAKER);
        assertEquals(
                first.get("id"),
                service.importExternal(external, raw, signature, MAKER).get("id"));
        assertEquals(
                0,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM warehouse_balance WHERE warehouse_code=?", Integer.class, external));
        assertThrows(ResponseStatusException.class, () -> service.receiveStock(external, receipt("IN", 10), MAKER));
        assertThrows(
                ResponseStatusException.class,
                () -> service.importExternal(
                        external, raw, signature, new WarehouseService.Actor("customer", "ROLE_CUSTOMER", "OTHER")));
    }

    @Test
    void manifestChangeAfterLoadCannotPassPreparation() {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        UUID id = allocate("OUT", 80);
        service.load(id, loadRequest(id), CHECKER);
        var item = items().get(0);
        item.setWeightKg(101.0);
        assertThrows(ResponseStatusException.class, () -> service.assertPrepared(c(), List.of(item)));
        assertThrows(ResponseStatusException.class, () -> service.assertManifestEditable(itemId));
    }

    @Test
    void physicalReceiptRequiresDepartureCorrectSealCountsAndHubScope() {
        var req = new WarehouseDtos.Receipt(
                shipmentCode, "HUB-QA", "SEAL-QA", 10, BigDecimal.valueOf(100), "qa://receiving-evidence/123");
        assertThrows(ResponseStatusException.class, () -> service.confirmReceipt(container, req, CHECKER));
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        UUID releaseId = allocate("OUT", 80);
        service.load(releaseId, loadRequest(releaseId), CHECKER);
        service.issueForDeparture(c(), "checker");
        jdbc.update("UPDATE container SET status='IN_TRANSIT' WHERE container_code=?", container);
        assertThrows(
                ResponseStatusException.class,
                () -> service.confirmReceipt(
                        container, req, new WarehouseService.Actor("hub", "ROLE_HUB_MANAGER", null, "OTHER")));
        service.confirmReceipt(container, req, CHECKER);
        assertEquals(
                "AT_HUB",
                jdbc.queryForObject(
                        "SELECT dispatch_status FROM container_cargo_manifest_item WHERE id=?", String.class, itemId));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM container_manifest_receipt WHERE container_code=?",
                        Integer.class,
                        container));
        service.confirmReceipt(container, req, CHECKER);
        assertNotNull(service.release(releaseId, CHECKER).get("handed_over_at"));
        assertDoesNotThrow(() -> jdbc.update(
                "UPDATE container SET assigned_shipment_id=NULL,assigned_shipment_code=NULL WHERE"
                        + " container_code=?",
                container));
    }

    @Test
    void forcedAuditWriteFailureRollsBackBothStockAndInvoiceRelease() {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        String trigger =
                "qa_fail_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        jdbc.execute("CREATE TRIGGER "
                + trigger
                + " BEFORE INSERT ON warehouse_movement FOR EACH ROW SIGNAL SQLSTATE '45000' SET"
                + " MESSAGE_TEXT='forced audit failure'");
        try {
            assertThrows(Exception.class, () -> allocate("OUT", 80));
            assertEquals(0, BigDecimal.ZERO.compareTo(balance("allocated")));
            assertEquals(
                    0,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM warehouse_release WHERE warehouse_code=?", Integer.class, warehouse));
            assertEquals(
                    1,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM warehouse_event WHERE warehouse_code=?", Integer.class, warehouse));
        } finally {
            jdbc.execute("DROP TRIGGER " + trigger);
        }
    }

    @Test
    void activeReleaseProtectsSharedShipmentContainerAndManifest() {
        service.receiveStock(warehouse, receipt("IN", 120), MAKER);
        UUID id = allocate("OUT", 80);
        assertThrows(Exception.class, () -> jdbc.update("UPDATE shipment SET is_deleted=true WHERE id=?", shipment));
        assertThrows(
                Exception.class,
                () -> jdbc.update("UPDATE container SET assigned_shipment_id=NULL WHERE container_code=?", container));
        assertThrows(
                Exception.class,
                () -> jdbc.update("UPDATE container_cargo_manifest_item SET is_deleted=true WHERE id=?", itemId));
        service.cancel(id, new WarehouseDtos.Cancel("CANCEL", "qa://adjustment-approval/123"), CHECKER);
        assertDoesNotThrow(
                () -> jdbc.update("UPDATE container_cargo_manifest_item SET weight_kg=101 WHERE id=?", itemId));
    }
}
