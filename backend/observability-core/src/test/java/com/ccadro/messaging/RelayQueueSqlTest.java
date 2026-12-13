package com.ccadro.messaging;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class RelayQueueSqlTest {
  JdbcTemplate jdbc;
  JdbcRelayQueue queue;
  final List<UUID> ids = new ArrayList<>();

  @BeforeEach
  void setup() {
    var ds =
        new DriverManagerDataSource(
            System.getenv("MYSQL_TEST_URL"),
            System.getenv("MYSQL_TEST_USER"),
            System.getenv("MYSQL_TEST_PASSWORD"));
    jdbc = new JdbcTemplate(ds);
    queue = new JdbcRelayQueue(jdbc, new DataSourceTransactionManager(ds), 120, 1);
  }

  UUID event(String aggregate) {
    UUID id = UUID.randomUUID();
    ids.add(id);
    jdbc.update(
        "INSERT INTO"
            + " outbox_event(id,aggregate_type,aggregate_id,event_type,kafka_topic,payload_json)"
            + " VALUES(?,?,?,'SHIPMENT_DISPATCHED','audit.synthetic','{}')",
        id.toString(),
        aggregate,
        UUID.randomUUID().toString());
    return id;
  }

  @AfterEach
  void cleanup() {
    for (var id : ids) jdbc.update("DELETE FROM outbox_event WHERE id=?", id.toString());
  }

  @Test
  void shipmentCannotClaimOrPublishPaymentRows() {
    UUID payment = event("PAYMENT_EVIDENCE"), shipment = event("DISPATCH_ORDER");
    var claims = queue.claim(JdbcRelayQueue.Queue.SHIPMENT);
    assertEquals(1, claims.size());
    assertEquals(shipment.toString(), claims.get(0).id().toString());
    assertTrue(queue.complete(claims.get(0), () -> {}));
    assertEquals(
        "PENDING",
        jdbc.queryForObject(
            "SELECT status FROM outbox_event WHERE id=?", String.class, payment.toString()));
  }

  @Test
  void concurrentWorkersClaimDifferentRows() throws Exception {
    event("DISPATCH_ORDER");
    event("DISPATCH_ORDER");
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      Callable<JdbcRelayQueue.Claim> action =
          () -> {
            start.await();
            return queue.claim(JdbcRelayQueue.Queue.SHIPMENT).get(0);
          };
      var one = pool.submit(action);
      var two = pool.submit(action);
      start.countDown();
      assertNotEquals(one.get(10, TimeUnit.SECONDS).id(), two.get(10, TimeUnit.SECONDS).id());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void claimsReleaseLocksBeforeNetworkAndOldWorkerCannotFinishRecoveredClaim() throws Exception {
    UUID id = event("DISPATCH_ORDER");
    var old = queue.claim(JdbcRelayQueue.Queue.SHIPMENT).get(0);
    // A second connection can lock the row while the claimed job is in flight.
    var ds = (DriverManagerDataSource) jdbc.getDataSource();
    try (var c = ds.getConnection();
        var s = c.createStatement()) {
      c.setAutoCommit(false);
      s.execute("SET innodb_lock_wait_timeout=1");
      s.executeQuery("SELECT id FROM outbox_event WHERE id='" + id + "' FOR UPDATE").close();
      c.rollback();
    }
    jdbc.update(
        "UPDATE outbox_event SET claimed_at=now()-INTERVAL 130 SECOND WHERE id=?", id.toString());
    var current = queue.claim(JdbcRelayQueue.Queue.SHIPMENT).get(0);
    assertNotEquals(old.token(), current.token());
    assertFalse(queue.complete(old, () -> fail("Stale worker ran DB effects")));
    assertTrue(queue.complete(current, () -> {}));
  }

  @Test
  void completionEffectsRollbackTogetherAndRetryHasBackoff() {
    UUID id = event("PAYMENT_EVIDENCE");
    var claim = queue.claim(JdbcRelayQueue.Queue.PAYMENT).get(0);
    assertThrows(
        IllegalStateException.class,
        () ->
            queue.complete(
                claim,
                () -> {
                  throw new IllegalStateException("Synthetic persistence failure");
                }));
    assertEquals(
        "PROCESSING",
        jdbc.queryForObject(
            "SELECT status FROM outbox_event WHERE id=?", String.class, id.toString()));
    queue.fail(claim, 10, 60, "Broker unavailable");
    assertTrue(queue.claim(JdbcRelayQueue.Queue.PAYMENT).isEmpty());
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT retry_count FROM outbox_event WHERE id=?", Integer.class, id.toString()));
  }

  @Test
  void failedPublicationAndRelatedStateRollbackTogetherThenReplayOnlyTheOwnedQueue() {
    UUID id = event("DISPATCH_ORDER");
    var claim = queue.claim(JdbcRelayQueue.Queue.SHIPMENT).get(0);
    assertThrows(
        IllegalStateException.class,
        () ->
            queue.fail(
                claim,
                1,
                60,
                "Synthetic failure",
                () -> {
                  throw new IllegalStateException("Related state unavailable");
                }));
    assertEquals(
        "PROCESSING",
        jdbc.queryForObject(
            "SELECT status FROM outbox_event WHERE id=?", String.class, id.toString()));
    queue.fail(claim, 1, 60, "Synthetic failure");
    assertFalse(
        queue.retryFailed(
            JdbcRelayQueue.Queue.PAYMENT, id.toString(), () -> fail("Wrong queue replayed")));
    assertTrue(queue.retryFailed(JdbcRelayQueue.Queue.SHIPMENT, id.toString(), () -> {}));
    assertFalse(
        queue.retryFailed(
            JdbcRelayQueue.Queue.SHIPMENT,
            id.toString(),
            () -> fail("A second replay was accepted")));
    assertEquals(1, queue.claim(JdbcRelayQueue.Queue.SHIPMENT).size());
  }

  @Test
  void alertsShareBusinessTransactionAndKeepTheSameOccurrenceId() {
    var ds = (DriverManagerDataSource) jdbc.getDataSource();
    var fields = new HashMap<String, Object>();
    fields.put("referenceId", UUID.randomUUID().toString());
    fields.put("eventType", "AUDIT_ALERT");
    fields.put("severity", "CRITICAL");
    fields.put("targetRole", "OPERATOR");
    var json = new com.fasterxml.jackson.databind.ObjectMapper();
    var tx =
        new org.springframework.transaction.support.TransactionTemplate(
            new DataSourceTransactionManager(ds));
    assertThrows(
        IllegalStateException.class,
        () ->
            tx.execute(
                status -> {
                  EmergencyRelay.enqueue(
                      jdbc,
                      json,
                      JdbcRelayQueue.Queue.TRACKING_ALERT,
                      "tracking-service",
                      "audit.synthetic",
                      fields);
                  throw new IllegalStateException("Business transaction failed");
                }));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM outbox_event WHERE aggregate_id=?",
            Integer.class,
            fields.get("referenceId")));
    UUID first =
        EmergencyRelay.enqueue(
            jdbc,
            json,
            JdbcRelayQueue.Queue.TRACKING_ALERT,
            "tracking-service",
            "audit.synthetic",
            fields);
    ids.add(first);
    UUID second =
        EmergencyRelay.enqueue(
            jdbc,
            json,
            JdbcRelayQueue.Queue.TRACKING_ALERT,
            "tracking-service",
            "audit.synthetic",
            fields);
    assertEquals(first, second);
    assertTrue(queue.claim(JdbcRelayQueue.Queue.SHIPMENT).isEmpty());
    assertEquals(1, queue.claim(JdbcRelayQueue.Queue.TRACKING_ALERT).size());
  }
}
