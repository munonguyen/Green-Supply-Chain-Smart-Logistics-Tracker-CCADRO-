package com.ccadro.carbon.ledger;

import static org.junit.jupiter.api.Assertions.*;

import com.ccadro.database.MySqlDataSource;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.server.ResponseStatusException;

/**
 * Uses real production migrations and transaction proxies. All coefficients are synthetic fixtures.
 */
@EnabledIfEnvironmentVariable(
    named = "CARBON_LEDGER_TEST_URL",
    matches = "jdbc:mysql://[^/]+/carbon_ledger_test_[a-zA-Z0-9_]+[?].*")
class MeasuredLedgerMysqlTest {
  static AnnotationConfigApplicationContext context;
  static MeasuredLedgerService service;
  static JdbcTemplate jdbc;
  static ObjectMapper json;
  static final String AUDIT = "ROLE_ESG_AUDITOR", OPS = "ROLE_DISPATCHER";
  static final Instant FROM = Instant.parse("2026-01-02T00:00:00Z"), TO = FROM.plusSeconds(7200);
  UUID trip, vehicle, shipment, profile, observation;

  @Configuration
  @EnableTransactionManagement(proxyTargetClass = true)
  static class Config {
    @Bean
    DataSource dataSource() {
      var ds =
          new DriverManagerDataSource(
              System.getenv("CARBON_LEDGER_TEST_URL"),
              System.getenv().getOrDefault("CARBON_LEDGER_TEST_USER", "root"),
              System.getenv("CARBON_LEDGER_TEST_PASSWORD"));
      return new MySqlDataSource(ds);
    }

    @Bean
    JdbcTemplate jdbc(DataSource ds) {
      return new JdbcTemplate(ds);
    }

    @Bean
    PlatformTransactionManager tx(DataSource ds) {
      return new DataSourceTransactionManager(ds);
    }

    @Bean
    ObjectMapper mapper() {
      return new ObjectMapper()
          .registerModule(new JavaTimeModule())
          .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
          .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    @Bean
    com.ccadro.carbon.energy.EnergyService energy(JdbcTemplate jdbc, ObjectMapper mapper) {
      return new com.ccadro.carbon.energy.EnergyService(
          jdbc, mapper, org.mockito.Mockito.mock(io.micrometer.tracing.Tracer.class), 30);
    }

    @Bean
    MeasuredLedgerService ledger(JdbcTemplate jdbc, ObjectMapper mapper) {
      return new MeasuredLedgerService(jdbc, mapper);
    }
  }

  @BeforeAll
  static void setup() {
    context = new AnnotationConfigApplicationContext(Config.class);
    service = context.getBean(MeasuredLedgerService.class);
    jdbc = context.getBean(JdbcTemplate.class);
    json = context.getBean(ObjectMapper.class);
  }

  @AfterAll
  static void close() {
    if (context != null) context.close();
  }

  @BeforeEach
  void fixture() {
    trip = UUID.randomUUID();
    vehicle = UUID.randomUUID();
    shipment = UUID.randomUUID();
    profile = UUID.randomUUID();
    observation = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO"
            + " vehicle(id,vehicle_code,plate_number,fuel_type,euro_standard,max_payload_tons,empty_weight_tons)"
            + " VALUES(?,?,?,'DIESEL','EURO_5',20,10)",
        vehicle,
        vehicle.toString(),
        "TEST");
    jdbc.update(
        "INSERT INTO"
            + " shipment(id,shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons)"
            + " VALUES(?,?,?,'Origin',ST_GeomFromText('POINT(10"
            + " 106)',4326),'Destination',ST_GeomFromText('POINT(11 107)',4326),10)",
        shipment,
        shipment.toString(),
        "SYNTHETIC_ONLY");
    UUID driver = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO driver(id,driver_code,full_name) VALUES(?,?,?)",
        driver,
        driver.toString(),
        "Synthetic Driver");
    jdbc.update(
        "INSERT INTO"
            + " trip(id,trip_code,shipment_id,vehicle_id,driver_id,start_time,end_time,status,actual_distance_meters)"
            + " VALUES(?,?,?,?,?,?,?,'COMPLETED',120000)",
        trip,
        trip.toString(),
        shipment,
        vehicle,
        driver,
        Timestamp.from(FROM),
        Timestamp.from(TO));
    jdbc.update(
        "INSERT INTO"
            + " vehicle_energy_profile(id,vehicle_id,revision,model_key,parameters_json,evidence_reference,created_by)"
            + " VALUES(?,?,0,?,CAST(? AS JSON),'Synthetic test profile','engineer')",
        profile,
        vehicle,
        "a".repeat(64),
        service.encode(
            new com.ccadro.energy.EnergyModel.Profile(
                "DIESEL", 10000, 30000, 7, .006, .4, .9, 35.8, 1, 2, .1, 0, 4, 2.5, 15)));
    fuel(observation, new BigDecimal("100"), null);
  }

  void fuel(UUID id, BigDecimal main, BigDecimal aux) {
    jdbc.update(
        "INSERT INTO"
            + " trip_energy_observation(id,trip_id,profile_id,measured_from,measured_to,method,actual_main_liters,actual_auxiliary_liters,base_predicted_main_liters,payload_kg,idle_share,profile_frozen_before_trip,feature_quality,conditions_json,measurement_json,evidence_reference,submitted_by)"
            + " VALUES(?,?,?,?,?,'CAN_CONSUMED_COUNTER',?,?,99,10000,0,true,'SYNTHETIC',JSON_OBJECT(),JSON_OBJECT('start',1000,'end',?),"
            + " 'Synthetic CAN export - not real fleet','driver')",
        id,
        trip,
        profile,
        Timestamp.from(FROM),
        Timestamp.from(TO),
        main,
        aux,
        new BigDecimal("1000").add(main));
    jdbc.update(
        "UPDATE trip_energy_observation SET"
            + " status='APPROVED',reviewed_by='fuel-reviewer',review_reference='Synthetic"
            + " independent review',reviewed_at=CURRENT_TIMESTAMP(6) WHERE id=?",
        id);
  }

  LedgerDtos.Factor definition(String fuel, String unit, BigDecimal ttw, BigDecimal wtt) {
    return new LedgerDtos.Factor(
        "TEST_ONLY",
        UUID.randomUUID().toString(),
        fuel,
        unit,
        "KWH".equals(unit) ? "ONBOARD_NET_CONSUMED_ELECTRICITY" : "TANK_CONSUMED",
        "VN",
        2026,
        "TEST_BLEND",
        Instant.parse("2026-01-01T00:00:00Z"),
        Instant.parse("2027-01-01T00:00:00Z"),
        "ELECTRIC".equals(fuel) ? BigDecimal.ZERO : new BigDecimal("2.5"),
        ttw,
        wtt,
        "Synthetic CO2e basis; not a published factor",
        "Synthetic fixture; not usable for production",
        "a".repeat(64),
        "Synthetic applicability review only");
  }

  UUID factor(BigDecimal wtt) {
    return approve(
        service.submitFactor(
            definition("DIESEL", "LITER", new BigDecimal("3"), wtt), "engineer", AUDIT));
  }

  LedgerDtos.Operations operations() {
    return new LedgerDtos.Operations(
        FROM,
        TO,
        List.of(
            new LedgerDtos.Leg(
                "LOADED",
                FROM,
                FROM.plusSeconds(6000),
                new BigDecimal("100"),
                BigDecimal.TEN,
                "Synthetic weigh/GPS record"),
            new LedgerDtos.Leg(
                "EMPTY",
                FROM.plusSeconds(6000),
                TO,
                new BigDecimal("20"),
                BigDecimal.ZERO,
                "Synthetic return GPS record")),
        LedgerMath.ALLOCATION,
        "Synthetic complete trip manifest");
  }

  UUID ops() {
    return approve(service.submitOperations(trip, operations(), "dispatcher", OPS));
  }

  UUID approve(Map<String, Object> row) {
    UUID id = UUID.fromString(row.get("id").toString());
    service.review(
        id, new LedgerDtos.Review(true, "Independent synthetic evidence review"), "auditor", AUDIT);
    return id;
  }

  LedgerDtos.Publish request(UUID op, UUID f, long version) {
    return new LedgerDtos.Publish(
        op,
        observation,
        null,
        f,
        null,
        "NONE_DECLARED",
        null,
        null,
        "Synthetic full-interval scope attestation",
        "VN",
        "TEST_BLEND",
        version);
  }

  Map<String, Object> publish(UUID op, UUID f, long version) {
    return service.publish(trip, request(op, f, version), "publisher", AUDIT);
  }

  JsonNode node(Object value) {
    return json.valueToTree(value);
  }

  void amount(String expected, JsonNode value) {
    assertTrue(value.isNumber(), value.toString());
    assertEquals(0, new BigDecimal(expected).compareTo(value.decimalValue()));
  }

  @Test
  void fuelCountsWholeIntervalOnceAndConservesAllocation() {
    var run = publish(ops(), factor(BigDecimal.ONE), 0);
    var output = node(run.get("output"));
    assertEquals(
        true, service.replay(UUID.fromString(run.get("id").toString()), AUDIT).get("reproducible"));
    assertEquals("CALCULATED", run.get("status"));
    amount("400", node(run.get("eligibleAmounts")).path("wtwCo2eKg"));
    amount("250", output.at("/amounts/ttwCo2Kg"));
    amount("300", output.at("/amounts/ttwCo2eKg"));
    amount("20", output.path("emptyRunningDistanceKm"));
    assertEquals(output.path("amounts"), output.at("/allocations/0/amounts"));
    amount("400", node(service.accounting(trip)).path("totalCo2eKg"));
    assertEquals("RECONCILED_ENERGY_V1", service.accounting(trip).getCalculationMethod());
  }

  @Test
  void missingWttPreservesTtwButNeverInventsWtwOrCo2e() {
    var run = publish(ops(), factor(null), 0);
    assertEquals("WTW_INCOMPLETE", run.get("status"));
    amount("300", node(run.get("eligibleAmounts")).path("ttwCo2eKg"));
    assertTrue(node(run.get("eligibleAmounts")).path("wtwCo2eKg").isNull());
    assertNull(service.accounting(trip).getTotalCo2eKg());
    assertNotNull(service.accounting(trip).getTtwCo2Kg());
  }

  @Test
  void co2OnlyDoesNotBecomeCo2e() {
    UUID f =
        approve(service.submitFactor(definition("DIESEL", "LITER", null, null), "engineer", AUDIT));
    var amounts = node(publish(ops(), f, 0).get("eligibleAmounts"));
    amount("250", amounts.path("ttwCo2Kg"));
    assertTrue(amounts.path("ttwCo2eKg").isNull());
  }

  @Test
  void independentApprovalAndRolesAreEnforced() {
    var row =
        service.submitFactor(
            definition("DIESEL", "LITER", BigDecimal.ONE, BigDecimal.ONE), "Admin", AUDIT);
    UUID id = UUID.fromString(row.get("id").toString());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.review(
                id, new LedgerDtos.Review(true, "Synthetic review"), "admin", "ROLE_ADMIN"));
    assertThrows(
        ResponseStatusException.class,
        () -> service.publish(trip, request(ops(), factor(BigDecimal.ONE), 0), "dispatcher", OPS));
    assertThrows(ResponseStatusException.class, () -> service.current(trip, "ROLE_CUSTOMER"));
  }

  @Test
  void operationsCorrectionsInvalidateOldNumbersAndCreateNewVersion() {
    UUID f = factor(BigDecimal.ONE);
    var old = publish(ops(), f, 0);
    UUID corrected = ops();
    assertEquals("STALE_EVIDENCE", service.current(trip, AUDIT).get("status"));
    assertNull(service.accounting(trip).getTotalCo2eKg());
    var next = publish(corrected, f, 1);
    assertEquals(2L, ((Number) next.get("version")).longValue());
    assertEquals(old.get("id"), next.get("previous_id"));
    assertNotNull(service.viewRun(UUID.fromString(old.get("id").toString()), AUDIT).get("output"));
  }

  @Test
  void fuelCorrectionInvalidatesLedgerAndPreservesHistory() {
    UUID op = ops(), f = factor(BigDecimal.ONE);
    var old = publish(op, f, 0);
    jdbc.update("UPDATE trip_energy_observation SET status='SUPERSEDED' WHERE id=?", observation);
    assertEquals("STALE_EVIDENCE", service.current(trip, AUDIT).get("status"));
    observation = UUID.randomUUID();
    fuel(observation, new BigDecimal("110"), null);
    var revised = publish(op, f, 1);
    amount("440", node(revised.get("eligibleAmounts")).path("wtwCo2eKg"));
    assertEquals(
        true, service.replay(UUID.fromString(old.get("id").toString()), AUDIT).get("reproducible"));
    amount(
        "400",
        node(service.viewRun(UUID.fromString(old.get("id").toString()), AUDIT).get("output"))
            .at("/amounts/wtwCo2eKg"));
  }

  @Test
  void withdrawalAndTripChangesInvalidateLiveAccounting() {
    UUID f = factor(BigDecimal.ONE);
    publish(ops(), f, 0);
    service.withdraw(f, "auditor", AUDIT);
    assertEquals("STALE_EVIDENCE", service.current(trip, AUDIT).get("status"));
    assertTrue(node(service.current(trip, AUDIT).get("eligibleAmounts")).isNull());
    UUID other = factor(BigDecimal.ONE);
    publish(ops(), other, 1);
    jdbc.update("UPDATE trip SET actual_distance_meters=125000 WHERE id=?", trip);
    assertEquals("STALE_EVIDENCE", service.current(trip, AUDIT).get("status"));
  }

  @Test
  void retryIsIdempotentAndDoesNotChangeVersion() {
    UUID op = ops(), f = factor(BigDecimal.ONE);
    var first = publish(op, f, 0);
    var retry = publish(op, f, 0);
    assertEquals(first.get("id"), retry.get("id"));
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM carbon_ledger_run WHERE trip_id=?", Integer.class, trip));
  }

  @Test
  void concurrentPublishSerializesAndDetectsConflicts() throws Exception {
    UUID op = ops(), f = factor(BigDecimal.ONE);
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      var a =
          pool.submit(
              () -> {
                start.await();
                return publish(op, f, 0);
              });
      var b =
          pool.submit(
              () -> {
                start.await();
                return publish(op, f, 0);
              });
      start.countDown();
      assertEquals(a.get(10, TimeUnit.SECONDS).get("id"), b.get(10, TimeUnit.SECONDS).get("id"));
    } finally {
      pool.shutdownNow();
    }
    UUID corrected = ops();
    var conflict = assertThrows(ResponseStatusException.class, () -> publish(corrected, f, 0));
    assertEquals(409, conflict.getStatusCode().value());
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM carbon_ledger_run WHERE trip_id=?", Integer.class, trip));
  }

  @Test
  void databaseRejectsRewritingEvidenceLedgerAndReports() {
    UUID op = ops();
    var run = publish(op, factor(BigDecimal.ONE), 0);
    assertThrows(
        Exception.class,
        () ->
            jdbc.update(
                "UPDATE carbon_ledger_run SET dataset_hash=? WHERE id=?",
                "b".repeat(64),
                run.get("id")));
    assertThrows(
        Exception.class,
        () -> jdbc.update("DELETE FROM carbon_ledger_run WHERE id=?", run.get("id")));
    assertThrows(
        Exception.class,
        () ->
            jdbc.update(
                "UPDATE carbon_evidence_revision SET definition_json=JSON_OBJECT() WHERE id=?",
                op));
    assertThrows(
        Exception.class, () -> jdbc.update("DELETE FROM carbon_evidence_revision WHERE id=?", op));
    var report = service.exportReport("auditor", AUDIT);
    assertEquals(
        report.get("content_hash"),
        MeasuredLedgerService.sha(service.encode(report.get("snapshot"))));
    assertThrows(
        Exception.class,
        () ->
            jdbc.update(
                "UPDATE carbon_ledger_report SET content_hash=? WHERE id=?",
                "b".repeat(64),
                report.get("id")));
  }

  @Test
  void intervalGapsUnknownEmptyAndWrongFactorAreBlocked() {
    var gap =
        new LedgerDtos.Operations(
            FROM,
            TO,
            List.of(
                new LedgerDtos.Leg(
                    "LOADED",
                    FROM,
                    TO.minusSeconds(1),
                    new BigDecimal("120"),
                    BigDecimal.TEN,
                    "Synthetic export")),
            LedgerMath.ALLOCATION,
            "Synthetic evidence");
    assertThrows(
        IllegalArgumentException.class,
        () -> service.submitOperations(trip, gap, "dispatcher", OPS));
    var wrong = definition("ELECTRIC", "KWH", BigDecimal.ZERO, BigDecimal.ONE);
    UUID f = approve(service.submitFactor(wrong, "engineer", AUDIT));
    assertThrows(IllegalArgumentException.class, () -> publish(ops(), f, 0));
    assertEquals("BLOCKED", service.current(trip, AUDIT).get("status"));
  }

  @Test
  void auxiliaryAlreadyIncludedIsNeverAddedTwice() {
    jdbc.update("UPDATE trip_energy_observation SET status='SUPERSEDED' WHERE id=?", observation);
    observation = UUID.randomUUID();
    fuel(observation, new BigDecimal("100"), new BigDecimal("10"));
    UUID op = ops(), f = factor(BigDecimal.ONE);
    assertThrows(IllegalArgumentException.class, () -> publish(op, f, 0));
    var included =
        new LedgerDtos.Publish(
            op,
            observation,
            null,
            f,
            null,
            "INCLUDED_IN_MAIN",
            null,
            null,
            "Synthetic main counter includes refrigerator",
            "VN",
            "TEST_BLEND",
            0L);
    var run = service.publish(trip, included, "auditor", AUDIT);
    amount("400", node(run.get("eligibleAmounts")).path("wtwCo2eKg"));
    var separate =
        new LedgerDtos.Publish(
            op,
            observation,
            null,
            f,
            f,
            "SEPARATELY_METERED",
            "DIESEL",
            "TEST_BLEND",
            "Synthetic separate auxiliary supply",
            "VN",
            "TEST_BLEND",
            1L);
    amount(
        "440",
        node(service.publish(trip, separate, "auditor", AUDIT).get("eligibleAmounts"))
            .path("wtwCo2eKg"));
  }

  @Test
  void electricConsumptionUsesMatchingBoundaryAndRetainsGridEmissions() {
    jdbc.update("UPDATE vehicle SET fuel_type='ELECTRIC' WHERE id=?", vehicle);
    var meter =
        new LedgerDtos.Electricity(
            FROM,
            TO,
            new BigDecimal("1000"),
            new BigDecimal("1200"),
            "SYNTHETIC_METER",
            "Synthetic calibration certificate",
            FROM.minusSeconds(86400),
            TO.plusSeconds(86400),
            "Synthetic independent meter export",
            "a".repeat(64));
    UUID electricity = approve(service.submitElectricity(trip, meter, "operator", OPS));
    UUID f =
        approve(
            service.submitFactor(
                definition("ELECTRIC", "KWH", BigDecimal.ZERO, new BigDecimal("0.5")),
                "engineer",
                AUDIT));
    var req =
        new LedgerDtos.Publish(
            ops(),
            null,
            electricity,
            f,
            null,
            "INCLUDED_IN_MAIN",
            null,
            null,
            "Synthetic all on-board electrical consumers",
            "VN",
            "TEST_BLEND",
            0L);
    var run = service.publish(trip, req, "auditor", AUDIT);
    amount("0", node(run.get("eligibleAmounts")).path("ttwCo2eKg"));
    amount("100", node(run.get("eligibleAmounts")).path("wtwCo2eKg"));
  }

  @Test
  void draftEvidenceAndUnfinishedTripsCannotPublish() {
    UUID submitted =
        UUID.fromString(
            service
                .submitFactor(
                    definition("DIESEL", "LITER", BigDecimal.ONE, BigDecimal.ONE),
                    "engineer",
                    AUDIT)
                .get("id")
                .toString());
    assertThrows(IllegalArgumentException.class, () -> publish(ops(), submitted, 0));
    jdbc.update("UPDATE trip SET status='IN_TRANSIT' WHERE id=?", trip);
    assertThrows(
        IllegalArgumentException.class,
        () -> service.submitOperations(trip, operations(), "operator", OPS));
  }

  @Test
  void concurrentOverlappingTripsCannotAccountForSameVehicleIntervalTwice() throws Exception {
    UUID firstTrip = trip,
        firstObservation = observation,
        firstOps = ops(),
        f = factor(BigDecimal.ONE);
    trip = UUID.randomUUID();
    observation = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO"
            + " trip(id,trip_code,shipment_id,vehicle_id,driver_id,start_time,end_time,status,actual_distance_meters)"
            + " SELECT"
            + " ?,?,shipment_id,vehicle_id,driver_id,start_time,end_time,status,actual_distance_meters"
            + " FROM trip WHERE id=?",
        trip,
        trip.toString(),
        firstTrip);
    fuel(observation, new BigDecimal("100"), null);
    UUID secondTrip = trip, secondOps = ops();
    var firstRequest =
        new LedgerDtos.Publish(
            firstOps,
            firstObservation,
            null,
            f,
            null,
            "NONE_DECLARED",
            null,
            null,
            "Synthetic complete-interval attestation",
            "VN",
            "TEST_BLEND",
            0L);
    var secondRequest = request(secondOps, f, 0);
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      var a =
          pool.submit(
              () -> {
                start.await();
                try {
                  service.publish(firstTrip, firstRequest, "auditor", AUDIT);
                  return true;
                } catch (IllegalArgumentException e) {
                  return false;
                }
              });
      var b =
          pool.submit(
              () -> {
                start.await();
                try {
                  service.publish(secondTrip, secondRequest, "auditor", AUDIT);
                  return true;
                } catch (IllegalArgumentException e) {
                  return false;
                }
              });
      start.countDown();
      assertNotEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM carbon_ledger_run WHERE trip_id IN(?,?)",
            Integer.class,
            firstTrip,
            secondTrip));
  }

  @Test
  void factorVersionCannotBeSilentlyReusedForDifferentCoefficients() {
    var definition = definition("DIESEL", "LITER", BigDecimal.ONE, BigDecimal.ONE);
    service.submitFactor(definition, "engineer", AUDIT);
    assertThrows(
        org.springframework.dao.DataIntegrityViolationException.class,
        () -> service.submitFactor(definition, "engineer", AUDIT));
  }

  @Test
  void httpRoutesValidateEvidenceAndExecuteRealSqlReconciliation() throws Exception {
    var mvc =
        org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(
                new LedgerController(service))
            .setMessageConverters(
                new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(
                    json))
            .build();
    String root = "/api/v1/carbon/ledger";
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    root + "/factors")
                .header("X-Auth-Username", "engineer")
                .header("X-Auth-Scope", AUDIT)
                .contentType("application/json")
                .content("{}"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isBadRequest());
    var response =
        mvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        root + "/factors")
                    .header("X-Auth-Username", "engineer")
                    .header("X-Auth-Scope", AUDIT)
                    .contentType("application/json")
                    .content(
                        json.writeValueAsString(
                            definition("DIESEL", "LITER", new BigDecimal("3"), BigDecimal.ONE))))
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andReturn();
    UUID id =
        UUID.fromString(
            json.readTree(response.getResponse().getContentAsByteArray())
                .at("/result/id")
                .asText());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    root + "/evidence/" + id + "/review")
                .header("X-Auth-Username", "ENGINEER")
                .header("X-Auth-Scope", AUDIT)
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        new LedgerDtos.Review(true, "Independent synthetic review"))))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isUnprocessableEntity());
    approve(Map.of("id", id));
    UUID op = ops();
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    root + "/trips/" + trip + "/publish")
                .header("X-Auth-Username", "publisher")
                .header("X-Auth-Scope", AUDIT)
                .contentType("application/json")
                .content(json.writeValueAsString(request(op, id, 0))))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.result.status")
                .value("CALCULATED"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.result.eligibleAmounts.wtwCo2eKg")
                .value(400));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    root + "/trips/" + trip)
                .header("X-Auth-Scope", "ROLE_CUSTOMER"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isForbidden());
  }

  @Test
  void exactDecimalCoefficientsAndSourceHashesSurviveDatabaseRoundTrip() {
    var base =
        definition(
            "DIESEL",
            "LITER",
            new BigDecimal("3.123456789123456789"),
            new BigDecimal("0.123456789123456789"));
    UUID f = approve(service.submitFactor(base, "engineer", AUDIT));
    var stored = service.viewEvidence(f, AUDIT);
    assertEquals(
        stored.get("content_hash"),
        MeasuredLedgerService.sha(stored.get("definition_json").toString()));
    assertTrue(stored.get("definition_json").toString().contains("3.123456789123456789"));
    var run = publish(ops(), f, 0);
    assertEquals(
        true, service.replay(UUID.fromString(run.get("id").toString()), AUDIT).get("reproducible"));
    assertEquals(
        run.get("dataset_hash"),
        MeasuredLedgerService.sha(service.encode(run.get("inputSnapshot"))));
    assertThrows(
        Exception.class,
        () ->
            jdbc.update(
                "INSERT INTO"
                    + " carbon_evidence_revision(id,kind,definition_json,content_hash,submitted_by)"
                    + " VALUES(?,'FACTOR',?,?,?)",
                UUID.randomUUID(),
                "{}",
                "b".repeat(64),
                "engineer"));
  }

  @Test
  void reviewedTankBalanceFlowsThroughExistingEnergyApiIntoLedger() throws Exception {
    var energy = context.getBean(com.ccadro.carbon.energy.EnergyService.class);
    var segments =
        List.of(
            new com.ccadro.energy.EnergyModel.Segment(120000, 7200, 0, 0, 0, 0d, 0d, false, false));
    var measured =
        new com.ccadro.carbon.energy.EnergyDtos.Observation(
            trip,
            profile,
            FROM,
            TO,
            "TANK_BALANCE",
            200d,
            140d,
            50,
            10,
            10000d,
            "Synthetic weighbridge ticket",
            null,
            null,
            segments,
            "Synthetic tank opening/refill/ending/removal evidence");
    var submitted = energy.observe(measured, "operator", OPS);
    UUID reconciled = UUID.fromString(submitted.get("id").toString());
    assertEquals("SUBMITTED", submitted.get("status"));
    energy.review(
        reconciled,
        new com.ccadro.carbon.energy.EnergyDtos.Review(
            true, "Independent synthetic tank reconciliation"),
        "energy-auditor",
        AUDIT);
    assertEquals(
        "SUPERSEDED",
        jdbc.queryForObject(
            "SELECT status FROM trip_energy_observation WHERE id=?", String.class, observation));
    observation = reconciled;
    var run = publish(ops(), factor(BigDecimal.ONE), 0);
    amount("400", node(run.get("eligibleAmounts")).path("wtwCo2eKg"));
    assertEquals(
        true, service.replay(UUID.fromString(run.get("id").toString()), AUDIT).get("reproducible"));
  }

  @Test
  void reviewCorrectionAndPublishUseCompatibleLockOrder() throws Exception {
    var energy = context.getBean(com.ccadro.carbon.energy.EnergyService.class);
    var segments =
        List.of(
            new com.ccadro.energy.EnergyModel.Segment(120000, 7200, 0, 0, 0, 0d, 0d, false, false));
    var measured =
        new com.ccadro.carbon.energy.EnergyDtos.Observation(
            trip,
            profile,
            FROM,
            TO,
            "CAN_CONSUMED_COUNTER",
            1000d,
            1110d,
            0,
            0,
            10000d,
            "Synthetic weighbridge ticket",
            null,
            null,
            segments,
            "Synthetic corrected CAN export");
    UUID corrected =
        UUID.fromString(energy.observe(measured, "operator", OPS).get("id").toString());
    UUID op = ops(), f = factor(BigDecimal.ONE);
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      var publish =
          pool.submit(
              () -> {
                start.await();
                try {
                  return publish(op, f, 0);
                } catch (IllegalArgumentException e) {
                  return Map.of("status", "BLOCKED");
                }
              });
      var review =
          pool.submit(
              () -> {
                start.await();
                return energy.review(
                    corrected,
                    new com.ccadro.carbon.energy.EnergyDtos.Review(
                        true, "Independent corrected CAN export review"),
                    "reviewer",
                    AUDIT);
              });
      start.countDown();
      publish.get(10, TimeUnit.SECONDS);
      assertEquals("APPROVED", review.get(10, TimeUnit.SECONDS).get("status"));
    } finally {
      pool.shutdownNow();
    }
    assertNull(service.accounting(trip).getTotalCo2eKg());
    observation = corrected;
    long current = ((Number) service.current(trip, AUDIT).getOrDefault("version", 0)).longValue();
    amount("440", node(publish(op, f, current).get("eligibleAmounts")).path("wtwCo2eKg"));
  }
}
