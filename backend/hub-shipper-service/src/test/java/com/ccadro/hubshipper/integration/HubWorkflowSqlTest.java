package com.ccadro.hubshipper.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.request.*;
import com.ccadro.hubshipper.entity.*;
import com.ccadro.hubshipper.repository.*;
import com.ccadro.hubshipper.service.HubShipperWorkspaceService;

/** Real migrated MySQL, real Spring transactions and hub mutex; no mocked repositories. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "HUB_TEST_MYSQL_URL", matches = ".+")
class HubWorkflowSqlTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean(name = "serviceIdentityClient")
    com.ccadro.security.IdentityIntrospectionClient identity;

    @Autowired
    HubShipperWorkspaceService service;

    @Autowired
    LocalDistributionHubRepository hubs;

    @Autowired
    HubLocalShipperRepository shippers;

    @Autowired
    ContainerCargoManifestItemRepository items;

    @Autowired
    HubShipperCodRemittanceRepository receipts;

    @Autowired
    HubShipperShiftSettlementRepository settlements;

    @Autowired
    JdbcTemplate db;

    @Autowired
    org.springframework.test.web.servlet.MockMvc http;

    final String hub = "TEST-HUB-" + UUID.randomUUID().toString().substring(0, 8);
    final String shipper = "TEST-S-" + UUID.randomUUID().toString().substring(0, 8);
    HubAuthContext driver, operator;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", () -> System.getenv("HUB_TEST_MYSQL_URL"));
        p.add("spring.datasource.username", () -> System.getenv().getOrDefault("HUB_TEST_MYSQL_USER", "root"));
        p.add("spring.datasource.password", () -> System.getenv("HUB_TEST_MYSQL_PASSWORD"));
        p.add("eureka.client.enabled", () -> false);
    }

    @BeforeEach
    void setup() {
        org.mockito.Mockito.when(identity.introspect("driver-token"))
                .thenReturn(new com.ccadro.security.IdentityIntrospectionClient.Claims(
                        true, "driver-test", "ROLE_DRIVER", null, null, hub, shipper, "fixture"));
        org.mockito.Mockito.when(identity.introspect("operator-token"))
                .thenReturn(new com.ccadro.security.IdentityIntrospectionClient.Claims(
                        true, "ops-test", "ROLE_OPERATOR", null, null, hub, null, "fixture"));
        hubs.saveAndFlush(LocalDistributionHub.builder()
                .hubCode(hub)
                .hubName("Test hub")
                .companyName("Synthetic test")
                .externalSystemName("TEST")
                .webhookEndpoint("https://example.test")
                .address("Test")
                .districtZone("TEST")
                .centerLat(21.0)
                .centerLng(105.0)
                .build());
        shippers.saveAndFlush(HubLocalShipper.builder()
                .shipperCode(shipper)
                .hubCode(hub)
                .accountUsername("driver-test")
                .fullName("Test driver")
                .phone("000")
                .vehicleType("MOTORBIKE")
                .vehiclePlate("TEST")
                .assignedZoneName("TEST")
                .assignedLat(21.0)
                .assignedLng(105.0)
                .currentLat(21.0)
                .currentLng(105.0)
                .shiftStatus("OFF_SHIFT")
                .build());
        driver = new HubAuthContext("driver-test", "ROLE_DRIVER", hub, shipper);
        operator = new HubAuthContext("ops-test", "ROLE_OPERATOR", hub, null);
        service.checkInHubShift(shipper, driver);
    }

    @AfterEach
    void cleanup() {
        db.update("DELETE FROM third_party_shipper_handover WHERE hub_code IN (?,?)", hub, hub + "-OTHER");
        for (String table : List.of(
                "hub_shipper_shift_settlement",
                "hub_shipper_cod_remittance",
                "container_cargo_manifest_item",
                "hub_local_shipper",
                "local_distribution_hub")) db.update("DELETE FROM " + table + " WHERE hub_code=?", hub);
    }

    String item(long amount) {
        String code = ("TEST-I-" + UUID.randomUUID().toString().substring(0, 8)).toUpperCase(Locale.ROOT);
        items.saveAndFlush(ContainerCargoManifestItem.builder()
                .itemCode(code)
                .hubCode(hub)
                .containerCode("TEST-C")
                .cargoName("Test")
                .cargoCategory("GENERAL")
                .consigneeName("Receiver")
                .consigneePhone("000")
                .deliveryAddress("Test")
                .deliveryZoneName("TEST")
                .deliveryLat(21.0)
                .deliveryLng(105.0)
                .weightKg(100.0)
                .slaWindow("TEST")
                .dispatchStatus("ASSIGNED_TO_SHIPPER")
                .assignedShipperCode(shipper)
                .assignedAt(Instant.now())
                .codAmountVnd(amount)
                .recipientOtpCode("1234")
                .build());
        return code;
    }

    void arrive(String code) {
        service.executeItemFieldAction(
                code, ItemFieldActionRequest.builder().action("PICKUP_DEPART").build(), driver);
        service.executeItemFieldAction(
                code,
                ItemFieldActionRequest.builder()
                        .action("CHECKIN_ARRIVAL")
                        .currentLat(21.0)
                        .currentLng(105.0)
                        .build(),
                driver);
    }

    SubmitPhotoPodRequest pod(String method) {
        return SubmitPhotoPodRequest.builder()
                .dispatchStatus("DELIVERED_POD")
                .proofImageUrl("https://example.test/test-proof.jpg")
                .recipientPodName("Actual receiver")
                .recipientOtpInput("1234")
                .codCollectionMethod(method)
                .build();
    }

    HubShipperCodRemittance requestCash() {
        return service.remitCodCash(
                RemitCodCashRequest.builder()
                        .hubCode(hub)
                        .shipperCode(shipper)
                        .paymentChannel("HUB_CASHIER")
                        .build(),
                driver);
    }

    void parallel(Runnable... jobs) throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(jobs.length);
        try {
            var futures = new ArrayList<Future<?>>();
            for (var job : jobs)
                futures.add(pool.submit(() -> {
                    try {
                        start.await();
                        job.run();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                }));
            start.countDown();
            for (var f : futures) f.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void workspaceReturnsOnlyBoundInboundAndHidesOtherCourierWallets() {
        for (String h : List.of(hub, hub + "-OTHER"))
            db.update(
                    "INSERT INTO"
                            + " third_party_shipper_handover(container_code,hub_code,destination_hub,shipper_company,external_system_name,external_tracking_ref,webhook_endpoint)"
                            + " VALUES(?,?,?,?,?,?,?)",
                    h + "-C",
                    h,
                    "Test destination",
                    "Test company",
                    "TEST",
                    "TEST-REF",
                    "https://example.test");
        var other = shippers.findByShipperCode(shipper).orElseThrow();
        other.setId(null);
        other.setShipperCode(shipper + "-B");
        other.setAccountUsername("other-driver");
        other.setCodHoldingVnd(900000L);
        shippers.saveAndFlush(other);
        var driverWs = service.getIsolatedWorkspace("driver-test", hub, null, driver);
        assertEquals(1, driverWs.getHubShippers().size());
        assertEquals(shipper, driverWs.getHubShippers().get(0).getShipperCode());
        assertTrue(driverWs.getIncomingHandovers().isEmpty());
        var operatorWs = service.getIsolatedWorkspace("ops-test", hub, null, operator);
        assertEquals(2, operatorWs.getHubShippers().size());
        assertEquals(1, operatorWs.getIncomingHandovers().size());
        assertEquals(hub + "-C", operatorWs.getIncomingHandovers().get(0).get("containerCode"));
    }

    @Test
    void emptyCurrentShiftClosesWithoutTryingToPayHistoricalPod() {
        String old = item(0);
        arrive(old);
        service.submitItemTrackingAndPhotoPod(old, pod(null), driver);
        db.update(
                "UPDATE container_cargo_manifest_item SET delivered_at=DATE_SUB(NOW(),INTERVAL 2"
                        + " DAY),assigned_at=DATE_SUB(NOW(),INTERVAL 2 DAY) WHERE item_code=?",
                old);
        assertEquals("OFF_SHIFT", service.endShiftCheckout(shipper, driver).getShiftStatus());
        assertTrue(settlements.findByShipperCodeOrderBySettledAtDesc(shipper).isEmpty());
    }

    @Test
    void httpConfirmationValidatesEvidenceAndTrustedActorScope() throws Exception {
        String code = item(100000);
        arrive(code);
        service.submitItemTrackingAndPhotoPod(code, pod("COLLECTED_CASH"), driver);
        var receipt = requestCash();
        var path = "/api/v1/hub-shipper/cod-remittances/" + receipt.getReceiptCode() + "/confirm";
        http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                        .contentType("application/json")
                        .content("{\"evidenceReference\":\"TEST-CASH-HTTP-001\"}")
                        .header("Authorization", "Bearer driver-token")
                        .header("X-Auth-Username", "ops-test")
                        .header("X-Auth-Scope", "ROLE_ADMIN")
                        .header("X-Auth-Hub-Code", hub)
                        .header("X-Auth-Shipper-Code", shipper))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                        .isForbidden());
        http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                        .contentType("application/json")
                        .content("{\"evidenceReference\":\"TEST-CASH-HTTP-001\"}")
                        .header("Authorization", "Bearer operator-token")
                        .header("X-Auth-Username", "someone-else")
                        .header("X-Auth-Scope", "ROLE_CUSTOMER")
                        .header("X-Auth-Hub-Code", hub))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                        .isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                "$.data.confirmationStatus")
                        .value("CONFIRMED"));
        assertEquals(0L, shippers.findByShipperCode(shipper).orElseThrow().getCodHoldingVnd());
    }

    @Test
    void simultaneousPodRetryCountsCashOnceAndNoLostUpdates() throws Exception {
        String a = item(100000), b = item(250000);
        arrive(a);
        arrive(b);
        parallel(
                () -> service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_CASH"), driver),
                () -> service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_CASH"), driver),
                () -> service.submitItemTrackingAndPhotoPod(b, pod("COLLECTED_CASH"), driver));
        assertEquals(350000L, shippers.findByShipperCode(shipper).orElseThrow().getCodHoldingVnd());
        assertThrows(
                IllegalArgumentException.class,
                () -> service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_QR"), driver));
        assertThrows(IllegalArgumentException.class, () -> service.softDeleteManifestItem(a, operator));
    }

    @Test
    void cashRequestFreezesItemsAndIndependentConfirmationPreservesNewCash() throws Exception {
        String a = item(100000);
        arrive(a);
        service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_CASH"), driver);
        var r = requestCash();
        assertEquals(r.getReceiptCode(), requestCash().getReceiptCode());
        assertEquals("PENDING_CONFIRMATION", r.getConfirmationStatus());
        assertEquals(100000L, shippers.findByShipperCode(shipper).orElseThrow().getCodHoldingVnd());
        assertThrows(
                SecurityException.class,
                () -> service.confirmCodRemittance(
                        r.getReceiptCode(),
                        new ConfirmCodRequest("TEST-PROOF-001"),
                        new HubAuthContext("driver-test", "ROLE_OPERATOR", hub, null)));
        String b = item(50000);
        arrive(b);
        service.submitItemTrackingAndPhotoPod(b, pod("COLLECTED_CASH"), driver);
        parallel(
                () -> service.confirmCodRemittance(
                        r.getReceiptCode(), new ConfirmCodRequest("TEST-PROOF-001"), operator),
                () -> service.confirmCodRemittance(
                        r.getReceiptCode(), new ConfirmCodRequest("TEST-PROOF-001"), operator));
        assertEquals(50000L, shippers.findByShipperCode(shipper).orElseThrow().getCodHoldingVnd());
        assertEquals("REMITTED", items.findByItemCode(a).orElseThrow().getCodStatus());
        assertEquals("COLLECTED_CASH", items.findByItemCode(b).orElseThrow().getCodStatus());
        assertThrows(
                IllegalArgumentException.class,
                () -> service.confirmCodRemittance(
                        r.getReceiptCode(), new ConfirmCodRequest("OTHER-PROOF-002"), operator));
        assertThrows(IllegalArgumentException.class, () -> service.endShiftCheckout(shipper, driver));
    }

    @Test
    void qrDeclarationNeedsStaffEvidenceBeforeSettlementAndShiftClose() {
        String a = item(125000);
        arrive(a);
        service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_QR"), driver);
        assertEquals(
                "QR_PENDING_CONFIRMATION", items.findByItemCode(a).orElseThrow().getCodStatus());
        assertEquals(
                0L,
                Objects.requireNonNullElse(
                        shippers.findByShipperCode(shipper).orElseThrow().getCodCollectedQrTodayVnd(), 0L));
        assertThrows(IllegalArgumentException.class, () -> service.endShiftCheckout(shipper, driver));
        assertThrows(
                SecurityException.class, () -> service.confirmQrCod(a, new ConfirmCodRequest("QR-PROOF-0001"), driver));
        service.confirmQrCod(a, new ConfirmCodRequest("QR-PROOF-0001"), operator);
        service.confirmQrCod(a, new ConfirmCodRequest("QR-PROOF-0001"), operator);
        assertEquals(125000L, shippers.findByShipperCode(shipper).orElseThrow().getCodCollectedQrTodayVnd());
        assertEquals("OFF_SHIFT", service.endShiftCheckout(shipper, driver).getShiftStatus());
        var today = Instant.now()
                .atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toLocalDate()
                .toString();
        assertEquals(
                1, settlements.findByShipperCodeOrderBySettledAtDesc(shipper).size());
    }

    @Test
    void historicalPodIsNotPaidAgainAndOnlyStaffReceivesReturn() {
        String old = item(0);
        arrive(old);
        service.submitItemTrackingAndPhotoPod(old, pod(null), driver);
        db.update(
                "UPDATE container_cargo_manifest_item SET delivered_at=DATE_SUB(NOW(),INTERVAL 2"
                        + " DAY),assigned_at=DATE_SUB(NOW(),INTERVAL 2 DAY) WHERE item_code=?",
                old);
        String current = item(0);
        arrive(current);
        service.submitItemTrackingAndPhotoPod(current, pod(null), driver);
        var settlement = service.settleShiftPod(
                SettleShiftPodRequest.builder()
                        .hubCode(hub)
                        .shipperCode(shipper)
                        .build(),
                driver);
        assertEquals(1, settlement.getDeliveredPodCount());
        assertEquals(1, settlement.getTotalStopsCount());
        String returned = item(0);
        arrive(returned);
        service.executeItemFieldAction(
                returned,
                ItemFieldActionRequest.builder()
                        .action("REPORT_RETURN_TO_HUB")
                        .reason("Receiver refused")
                        .build(),
                driver);
        assertThrows(
                SecurityException.class,
                () -> service.executeItemFieldAction(
                        returned,
                        ItemFieldActionRequest.builder()
                                .action("SCAN_HUB_RETURN")
                                .build(),
                        driver));
        assertThrows(IllegalArgumentException.class, () -> service.endShiftCheckout(shipper, driver));
        var result = service.executeItemFieldAction(
                returned,
                ItemFieldActionRequest.builder().action("SCAN_HUB_RETURN").build(),
                operator);
        assertEquals("ops-test", result.getHubReturnReceivedBy());
    }

    @Test
    void shiftAndPodCannotBypassGatesAndHubScopeIsEnforced() {
        String a = item(10000);
        var first = shippers.findByShipperCode(shipper).orElseThrow().getShiftCheckedInAt();
        assertEquals(first, service.checkInHubShift(shipper, driver).getShiftCheckedInAt());
        assertThrows(
                IllegalArgumentException.class,
                () -> service.submitItemTrackingAndPhotoPod(a, pod("COLLECTED_CASH"), driver));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.updateShipperTelemetryAndShift(
                        shipper,
                        ShipperTelemetryUpdateRequest.builder()
                                .shiftStatus("OFF_SHIFT")
                                .build(),
                        driver));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.updateShipperProfile(
                        shipper,
                        UpdateShipperProfileRequest.builder()
                                .shiftStatus("OFF_SHIFT")
                                .build(),
                        driver));
        arrive(a);
        assertEquals(
                1,
                service.executeItemFieldAction(
                                a,
                                ItemFieldActionRequest.builder()
                                        .action("PICKUP_DEPART")
                                        .build(),
                                driver)
                        .getDeliveryAttemptCount());
        assertThrows(
                SecurityException.class,
                () -> service.submitItemTrackingAndPhotoPod(
                        a, pod("COLLECTED_CASH"), new HubAuthContext("other", "ROLE_DRIVER", "OTHER", shipper)));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.executeItemFieldAction(
                        a,
                        ItemFieldActionRequest.builder()
                                .action("CHECKIN_ARRIVAL")
                                .build(),
                        driver));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.submitItemTrackingAndPhotoPod(
                        a,
                        SubmitPhotoPodRequest.builder()
                                .dispatchStatus("DELIVERED_POD")
                                .proofImageUrl("https://example.test/proof")
                                .recipientPodName("Receiver")
                                .codCollectionMethod("COLLECTED_CASH")
                                .build(),
                        driver));
    }

    @Autowired
    com.ccadro.hubshipper.service.HubPagedWorkspaceService paged;

    @Autowired
    com.ccadro.hubshipper.service.HubWorkflowLock locks;

    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactions;

    @Test
    void boundedWorkspaceUsesWholeScopeSummaryAndFindsBarcodeOffPage() {
        String last = null;
        for (int i = 0; i < 25; i++) last = item(0);
        var first = paged.read(Map.of("hubCode", hub, "size", "10"), driver);
        assertEquals(10, first.workspace().getManifestItems().size());
        assertEquals(25L, ((Number) first.summary().get("totalItems")).longValue());
        assertEquals(true, ((Map<?, ?>) first.pages().get("manifestItems")).get("hasNext"));
        var second = paged.read(Map.of("hubCode", hub, "size", "10", "manifestItemsPage", "1"), driver);
        var seen = new HashSet<String>();
        first.workspace().getManifestItems().forEach(row -> seen.add(row.getItemCode()));
        assertTrue(second.workspace().getManifestItems().stream().noneMatch(row -> seen.contains(row.getItemCode())));
        String offPage = second.workspace().getManifestItems().get(0).getItemCode();
        assertEquals(offPage, paged.item(offPage, driver).getItemCode());
        assertThrows(SecurityException.class, () -> paged.read(Map.of("hubCode", hub + "-OTHER"), driver));
        assertThrows(
                SecurityException.class,
                () -> paged.item(
                        first.workspace().getManifestItems().get(0).getItemCode(),
                        new HubAuthContext("other", "ROLE_DRIVER", hub, "OTHER")));
        String search = first.workspace().getManifestItems().get(0).getItemCode();
        assertEquals(
                1,
                paged.read(Map.of("hubCode", hub, "q", search), driver)
                        .workspace()
                        .getManifestItems()
                        .size());
        assertEquals(
                0,
                paged.read(Map.of("hubCode", hub, "q", "%_"), driver)
                        .workspace()
                        .getManifestItems()
                        .size());
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> paged.read(Map.of("hubCode", hub, "size", "101"), driver));
        // A page without unresolved items must never allow checkout of the other 25 assigned items.
        assertThrows(IllegalArgumentException.class, () -> service.endShiftCheckout(shipper, driver));
    }

    @Test
    void separateShippersInSameHubDoNotShareWalletMutex() throws Exception {
        var second = shippers.findByShipperCode(shipper).orElseThrow();
        second.setId(null);
        second.setShipperCode(shipper + "-B");
        second.setAccountUsername("other-driver");
        shippers.saveAndFlush(second);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(3);
        try {
            var held = pool.submit(() -> tx.execute(status -> {
                locks.shipper(shipper);
                locked.countDown();
                try {
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException error) {
                    throw new RuntimeException(error);
                }
                return true;
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));
            var same = pool.submit(() -> tx.execute(status -> {
                locks.shipper(shipper);
                return true;
            }));
            var other = pool.submit(() -> tx.execute(status -> {
                locks.shipper(shipper + "-B");
                return true;
            }));
            assertTrue(other.get(3, TimeUnit.SECONDS));
            assertFalse(same.isDone());
            release.countDown();
            assertTrue(held.get(5, TimeUnit.SECONDS));
            assertTrue(same.get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
