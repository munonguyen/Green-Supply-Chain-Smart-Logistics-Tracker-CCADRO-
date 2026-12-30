package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.ccadro.carbon.configuration.CcadroProperties;
import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.entity.EmissionCalculation;
import com.ccadro.carbon.mapper.*;
import com.ccadro.carbon.repository.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** Synthetic records verify versioning and transaction behaviour, not real-world emissions. */
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*(?:_ci|warehouse_fix_).*")
@SpringJUnitConfig(CarbonAccountingMySqlTest.Config.class)
class CarbonAccountingMySqlTest {
  @Configuration
  @EnableAutoConfiguration
  @EntityScan(basePackageClasses = EmissionCalculation.class)
  @EnableJpaRepositories(
      basePackageClasses = EmissionCalculationRepository.class,
      excludeFilters =
          @ComponentScan.Filter(
              type = FilterType.REGEX,
              pattern = "^(?!.*(?:EmissionCalculation|EmissionFactor)Repository$).*"))
  static class Config {
    @Bean
    EmissionAccountingService accounting(
        EmissionFactorRepository factors, EmissionCalculationRepository calculations) {
      return new EmissionAccountingService(
          factors, calculations, new CarbonMapperImpl(), new CcadroProperties());
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    r.add("spring.datasource.url", () -> System.getenv("MYSQL_TEST_URL"));
    r.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USER"));
    r.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
    r.add("spring.datasource.hikari.transaction-isolation", () -> "TRANSACTION_READ_COMMITTED");
    r.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    r.add("spring.jpa.properties.hibernate.type.preferred_uuid_jdbc_type", () -> "CHAR");
    r.add("spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type", () -> "TIMESTAMP");
    r.add("spring.jpa.properties.hibernate.jdbc.time_zone", () -> "UTC");
    r.add("eureka.client.enabled", () -> false);
  }

  @Autowired EmissionAccountingService service;
  @Autowired JdbcTemplate jdbc;
  UUID shipment = UUID.randomUUID(),
      trip = UUID.randomUUID(),
      vehicle = UUID.randomUUID(),
      driver = UUID.randomUUID(),
      factor = UUID.randomUUID();
  String fuel;

  @BeforeEach
  void fixture() {
    fuel = "QA_" + UUID.randomUUID().toString().substring(0, 8);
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
            + " VALUES(?,?,'QA-TEST',?,'EURO_5',20,10)",
        vehicle,
        "V-" + vehicle,
        fuel);
    jdbc.update(
        "INSERT INTO driver(id,driver_code,full_name) VALUES(?,?,'Synthetic QA')",
        driver,
        "D-" + driver);
    jdbc.update(
        "INSERT INTO"
            + " trip(id,trip_code,shipment_id,vehicle_id,driver_id,status,start_time,arrived_at,arrival_status,actual_distance_meters)"
            + " VALUES(?,?,?,?,?,'COMPLETED',UTC_TIMESTAMP(6)-INTERVAL 1"
            + " HOUR,UTC_TIMESTAMP(6),'DELIVERED',100000)",
        trip,
        "T-" + trip,
        shipment,
        vehicle,
        driver);
    jdbc.update(
        "INSERT INTO"
            + " emission_factor(id,factor_code,fuel_type,vehicle_category,euro_standard,empty_factor_kg_per_km,full_factor_kg_per_km,default_tonne_km_factor,source_reference)"
            + " VALUES(?,?,?,'HDV','EURO_5',0.5,1,0.08,'SYNTHETIC_CONCURRENCY_TEST')",
        factor,
        "F-" + factor,
        fuel);
  }

  EmissionCalculationRequest request(String selectedFuel) {
    return EmissionCalculationRequest.builder()
        .tripId(trip)
        .calculationType("POST_TRIP_ACCOUNTING")
        .cargoPayloadTons(BigDecimal.TEN)
        .totalDistanceKm(new BigDecimal("100"))
        .fuelType(selectedFuel)
        .euroStandard("EURO_5")
        .build();
  }

  @AfterEach
  void cleanup() {
    jdbc.update("DELETE FROM emission_calculation WHERE trip_id=?", trip);
    jdbc.update("DELETE FROM trip WHERE id=?", trip);
    jdbc.update("DELETE FROM shipment WHERE id=?", shipment);
    jdbc.update("DELETE FROM vehicle WHERE id=?", vehicle);
    jdbc.update("DELETE FROM driver WHERE id=?", driver);
    jdbc.update("DELETE FROM emission_factor WHERE id=?", factor);
  }

  @Test
  void concurrentRecalculationsHaveDistinctVersionsAndOneCurrentResult() throws Exception {
    var pool = Executors.newFixedThreadPool(2);
    var gate = new CountDownLatch(1);
    try {
      Callable<Integer> work =
          () -> {
            gate.await();
            return service.calculateGlecV3Emissions(request(fuel)).getVersionNumber();
          };
      var one = pool.submit(work);
      var two = pool.submit(work);
      gate.countDown();
      assertEquals(
          Set.of(1, 2),
          new HashSet<>(List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS))));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM emission_calculation WHERE trip_id=? AND"
                  + " calculation_status='CALCULATED'",
              Integer.class,
              trip));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM emission_calculation WHERE trip_id=? AND"
                  + " calculation_status='SUPERSEDED'",
              Integer.class,
              trip));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void blockedRecalculationRetainsLastValidAccountingResult() {
    assertEquals(
        "CALCULATED", service.calculateGlecV3Emissions(request(fuel)).getCalculationStatus());
    var blocked = service.calculateGlecV3Emissions(request("UNKNOWN"));
    assertEquals("BLOCKED", blocked.getCalculationStatus());
    assertNull(blocked.getTotalCo2eKg());
    assertEquals(2, blocked.getVersionNumber());
    assertEquals(
        1,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM emission_calculation WHERE trip_id=? AND"
                + " calculation_status='CALCULATED'",
            Integer.class,
            trip));
  }
}
