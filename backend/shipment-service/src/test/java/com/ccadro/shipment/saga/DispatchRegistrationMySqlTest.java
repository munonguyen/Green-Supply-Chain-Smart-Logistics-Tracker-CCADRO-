package com.ccadro.shipment.saga;

import static org.junit.jupiter.api.Assertions.*;

import com.ccadro.shipment.exception.*;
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
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*(?:_ci|warehouse_fix_).*")
class DispatchRegistrationMySqlTest {
  @Configuration
  @EnableTransactionManagement
  static class Config {
    @Bean
    DataSource source() {
      return new com.ccadro.database.MySqlDataSource(
          new DriverManagerDataSource(
              System.getenv("MYSQL_TEST_URL"),
              System.getenv("MYSQL_TEST_USER"),
              System.getenv("MYSQL_TEST_PASSWORD")));
    }

    @Bean
    JdbcTemplate jdbc(DataSource source) {
      return new JdbcTemplate(source);
    }

    @Bean
    PlatformTransactionManager manager(DataSource source) {
      return new DataSourceTransactionManager(source);
    }

    @Bean
    SharedDatabaseTripRegistration registration(JdbcTemplate jdbc) {
      return new SharedDatabaseTripRegistration(jdbc);
    }
  }

  AnnotationConfigApplicationContext context;
  JdbcTemplate jdbc;
  SharedDatabaseTripRegistration registration;
  TransactionTemplate transaction;
  UUID shipment = UUID.randomUUID(),
      vehicle = UUID.randomUUID(),
      driver = UUID.randomUUID(),
      route = UUID.randomUUID();

  @BeforeEach
  void setup() {
    context = new AnnotationConfigApplicationContext(Config.class);
    jdbc = context.getBean(JdbcTemplate.class);
    registration = context.getBean(SharedDatabaseTripRegistration.class);
    transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    jdbc.update(
        "INSERT INTO"
            + " shipment(id,shipment_code,customer_id,origin_name,origin_geom,destination_name,destination_geom,cargo_weight_tons)"
            + " VALUES(?,?,'QA','Origin',ST_GeomFromText('POINT(106"
            + " 10)',4326,'axis-order=long-lat'),'Destination',ST_GeomFromText('POINT(106.1"
            + " 10.1)',4326,'axis-order=long-lat'),10)",
        shipment,
        "S-" + shipment);
    jdbc.update(
        "INSERT INTO"
            + " vehicle(id,vehicle_code,plate_number,fuel_type,euro_standard,max_payload_tons,empty_weight_tons)"
            + " VALUES(?,?,'QA-TEST','DIESEL','EURO_5',20,10)",
        vehicle,
        "V-" + vehicle);
    jdbc.update(
        "INSERT INTO driver(id,driver_code,full_name) VALUES(?,?,'QA Driver')",
        driver,
        "D-" + driver);
    jdbc.update(
        "INSERT INTO route_version(id,shipment_id,total_distance_meters,total_duration_seconds)"
            + " VALUES(?,?,10000,1200)",
        route,
        shipment);
  }

  @AfterEach
  void close() {
    jdbc.update("DELETE FROM trip WHERE shipment_id=?", shipment);
    jdbc.update("DELETE FROM route_version WHERE id=?", route);
    jdbc.update("DELETE FROM shipment WHERE id=?", shipment);
    jdbc.update("DELETE FROM driver WHERE id=?", driver);
    jdbc.update("DELETE FROM vehicle WHERE id=?", vehicle);
    context.close();
  }

  UUID register() {
    return registration.register(shipment, vehicle, driver, route);
  }

  @Test
  void registrationJoinsParentLocksAndFailureRollsBackTripAndAssetReservation() {
    assertThrows(
        org.springframework.transaction.IllegalTransactionStateException.class, this::register);
    assertThrows(
        AppException.class,
        () ->
            transaction.execute(
                status -> {
                  jdbc.queryForObject(
                      "SELECT id FROM shipment WHERE id=? FOR UPDATE", String.class, shipment);
                  jdbc.update("UPDATE vehicle SET status='ASSIGNED' WHERE id=?", vehicle);
                  jdbc.update("UPDATE driver SET status='ASSIGNED' WHERE id=?", driver);
                  assertNotNull(register());
                  throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT);
                }));
    assertEquals(
        0,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM trip WHERE shipment_id=?", Integer.class, shipment));
    assertEquals(
        "AVAILABLE",
        jdbc.queryForObject("SELECT status FROM vehicle WHERE id=?", String.class, vehicle));
    assertEquals(
        "AVAILABLE",
        jdbc.queryForObject("SELECT status FROM driver WHERE id=?", String.class, driver));
    assertNotNull(transaction.execute(status -> register()));
  }

  @Test
  void concurrentRetriesUseOneScheduledTripAndCannotOverwriteStartedTrip() throws Exception {
    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    try {
      Callable<UUID> work =
          () -> {
            start.await();
            return transaction.execute(status -> register());
          };
      var first = pool.submit(work);
      var second = pool.submit(work);
      start.countDown();
      UUID id = first.get(15, TimeUnit.SECONDS);
      assertEquals(id, second.get(15, TimeUnit.SECONDS));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM trip WHERE shipment_id=?", Integer.class, shipment));
      jdbc.update("UPDATE trip SET status='EN_ROUTE',start_time=UTC_TIMESTAMP(6) WHERE id=?", id);
      assertThrows(AppException.class, () -> transaction.execute(status -> register()));
      assertEquals(
          "EN_ROUTE", jdbc.queryForObject("SELECT status FROM trip WHERE id=?", String.class, id));
    } finally {
      pool.shutdownNow();
    }
  }
}
