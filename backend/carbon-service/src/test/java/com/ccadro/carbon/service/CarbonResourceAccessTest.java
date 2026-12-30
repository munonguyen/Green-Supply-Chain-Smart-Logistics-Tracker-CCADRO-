package com.ccadro.carbon.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

class CarbonResourceAccessTest {
  final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  final CarbonResourceAccess access = new CarbonResourceAccess(jdbc);
  final UUID trip = UUID.randomUUID();
  final Map<String, Object> row = new HashMap<>();

  @BeforeEach
  void setup() {
    row.put("account_username", "driver-a");
    row.put("customer_id", "BUYER-A");
    row.put("status", "COMPLETED");
    row.put("actual_distance_meters", new BigDecimal("42500"));
    row.put("cargo_weight_tons", new BigDecimal("10"));
    row.put("fuel_type", "DIESEL");
    row.put("euro_standard", "EURO_5");
    when(jdbc.queryForList(anyString(), eq(trip))).thenReturn(List.of(row));
  }

  MockHttpServletRequest actor(String name, String role) {
    var http = new MockHttpServletRequest();
    http.addHeader("X-Auth-Username", name);
    http.addHeader("X-Auth-Scope", role);
    return http;
  }

  @Test
  void driversCannotReadOrWriteAnotherDriversTrip() {
    assertDoesNotThrow(() -> access.requireTrip(trip, actor("driver-a", "ROLE_DRIVER"), true));
    assertEquals(
        403,
        assertThrows(
                ResponseStatusException.class,
                () -> access.requireTrip(trip, actor("driver-b", "ROLE_DRIVER"), false))
            .getStatusCode()
            .value());
  }

  @Test
  void customerMustOwnTripAndCannotWriteAccountingEvenWhenOwner() {
    when(jdbc.queryForObject(
            contains("FROM users u"), eq(Integer.class), eq("buyer"), eq("BUYER-A")))
        .thenReturn(0, 1);
    assertThrows(
        ResponseStatusException.class,
        () -> access.requireTrip(trip, actor("buyer", "ROLE_CUSTOMER"), false));
    assertDoesNotThrow(() -> access.requireTrip(trip, actor("buyer", "ROLE_CUSTOMER"), false));
    assertThrows(
        ResponseStatusException.class,
        () -> access.requireTrip(trip, actor("buyer", "ROLE_CUSTOMER"), true));
  }

  @Test
  void accountingRequiresCompletedTripAndUsesAuthoritativePayloadFuelAndGps() {
    var request =
        EmissionCalculationRequest.builder()
            .tripId(trip)
            .calculationType("POST_TRIP_ACCOUNTING")
            .totalDistanceKm(new BigDecimal("42.5"))
            .cargoPayloadTons(BigDecimal.TEN)
            .fuelType("ELECTRIC")
            .build();
    row.put("status", "EN_ROUTE");
    assertThrows(
        ResponseStatusException.class,
        () -> access.prepareCalculation(request, actor("driver-a", "ROLE_DRIVER")));
    row.put("status", "COMPLETED");
    request.setTotalDistanceKm(new BigDecimal("100"));
    assertThrows(
        ResponseStatusException.class,
        () -> access.prepareCalculation(request, actor("driver-a", "ROLE_DRIVER")));
    request.setTotalDistanceKm(new BigDecimal("42.5"));
    access.prepareCalculation(request, actor("driver-a", "ROLE_DRIVER"));
    assertEquals("DIESEL", request.getFuelType());
    assertEquals("EURO_5", request.getEuroStandard());
    assertEquals("GPS_ACTUAL", request.getDistanceSource());
  }

  @Test
  void hubScopedAccountsCannotReadGlobalReports() {
    when(jdbc.queryForObject(contains("assigned_hub_code"), eq(Integer.class), eq("hub")))
        .thenReturn(0);
    assertThrows(
        ResponseStatusException.class, () -> access.requireStaff(actor("hub", "ROLE_OPERATOR")));
  }
}
