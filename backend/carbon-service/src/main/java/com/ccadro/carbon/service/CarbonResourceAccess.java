package com.ccadro.carbon.service;

import com.ccadro.carbon.dto.request.EmissionCalculationRequest;
import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Object-level access is evaluated from current server-side ownership, never from a query
 * parameter.
 */
@Component
@RequiredArgsConstructor
public class CarbonResourceAccess {
  private final JdbcTemplate jdbc;

  private Set<String> roles(HttpServletRequest request) {
    String value = request.getHeader("X-Auth-Scope");
    return value == null ? Set.of() : new HashSet<>(Arrays.asList(value.split("\\s+")));
  }

  private String actor(HttpServletRequest request) {
    String actor = request.getHeader("X-Auth-Username");
    if (actor == null || actor.isBlank())
      throw status(HttpStatus.UNAUTHORIZED, "Thiếu danh tính đã xác thực");
    return actor;
  }

  public void requireStaff(HttpServletRequest request) {
    String user = actor(request);
    var roles = roles(request);
    if (roles.contains("ROLE_ADMIN")) return;
    if (Collections.disjoint(
        roles,
        Set.of("ROLE_OPERATOR", "ROLE_DISPATCHER", "ROLE_SAFETY_MANAGER", "ROLE_ESG_AUDITOR")))
      throw status(HttpStatus.FORBIDDEN, "Báo cáo tổng hợp chỉ dành cho nhân sự được phân quyền");
    Integer count =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM users WHERE username=? AND NOT is_deleted AND status='ACTIVE' AND"
                + " (assigned_hub_code IS NULL OR assigned_hub_code='')",
            Integer.class,
            user);
    if (count == null || count != 1)
      throw status(
          HttpStatus.FORBIDDEN, "Tài khoản theo hub không được đọc toàn bộ dữ liệu carbon");
  }

  public Map<String, Object> requireTrip(UUID id, HttpServletRequest request, boolean write) {
    String user = actor(request);
    var roles = roles(request);
    var rows =
        jdbc.queryForList(
            "SELECT"
                + " t.id,t.shipment_id,t.status,t.start_time,t.arrival_status,t.arrived_at,t.actual_distance_meters,s.customer_id,s.cargo_weight_tons,d.account_username,v.fuel_type,v.euro_standard"
                + " FROM trip t JOIN shipment s ON s.id=t.shipment_id LEFT JOIN driver d ON"
                + " d.id=t.driver_id LEFT JOIN vehicle v ON v.id=t.vehicle_id WHERE t.id=? AND NOT"
                + " t.is_deleted AND NOT s.is_deleted",
            id);
    if (rows.size() != 1) throw status(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
    var row = rows.get(0);
    if (!Collections.disjoint(
        roles,
        Set.of(
            "ROLE_ADMIN",
            "ROLE_OPERATOR",
            "ROLE_DISPATCHER",
            "ROLE_SAFETY_MANAGER",
            "ROLE_ESG_AUDITOR"))) {
      requireStaff(request);
      return row;
    }
    if (roles.contains("ROLE_DRIVER")
        && user.equalsIgnoreCase(Objects.toString(row.get("account_username"), ""))) return row;
    if (!write && roles.contains("ROLE_CUSTOMER")) {
      Integer owner =
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM users u LEFT JOIN companies c ON c.id=u.company_id WHERE"
                  + " u.username=? AND NOT u.is_deleted AND u.status='ACTIVE' AND"
                  + " COALESCE(NULLIF(u.customer_id,''),c.company_code)=?",
              Integer.class,
              user,
              row.get("customer_id"));
      if (owner != null && owner == 1) return row;
    }
    throw status(HttpStatus.FORBIDDEN, "Chuyến không thuộc phạm vi dữ liệu được cấp quyền");
  }

  public void prepareCalculation(EmissionCalculationRequest request, HttpServletRequest http) {
    var row = requireTrip(request.getTripId(), http, true);
    String type =
        request.getCalculationType() == null || request.getCalculationType().isBlank()
            ? "POST_TRIP_ACCOUNTING"
            : request.getCalculationType().trim().toUpperCase(Locale.ROOT);
    request.setCalculationType(type);
    if (!Set.of("POST_TRIP", "POST_TRIP_ACCOUNTING").contains(type)) return;
    require("COMPLETED".equals(row.get("status")), "Chỉ hạch toán sau chuyến đã hoàn tất");
    BigDecimal distance = distance(row), payload = decimal(row, "cargo_weight_tons");
    require(
        request.getEmptyRunningDistanceKm() == null
            || request.getEmptyRunningDistanceKm().signum() == 0,
        "Cự ly chạy rỗng cần được xác minh bằng đoạn hành trình riêng");
    request.setEmptyRunningDistanceKm(BigDecimal.ZERO);
    require(
        request.getTotalDistanceKm() != null
            && request
                    .getTotalDistanceKm()
                    .subtract(distance)
                    .abs()
                    .compareTo(new BigDecimal("0.01"))
                <= 0,
        "Cự ly không khớp GPS của chuyến");
    require(
        request.getCargoPayloadTons() != null
            && request
                    .getCargoPayloadTons()
                    .subtract(payload)
                    .abs()
                    .compareTo(new BigDecimal("0.005"))
                <= 0,
        "Khối lượng không khớp vận đơn");
    request.setTotalDistanceKm(distance);
    request.setCargoPayloadTons(payload);
    request.setDistanceSource("GPS_ACTUAL");
    request.setFuelType(required(row, "fuel_type"));
    request.setEuroStandard(required(row, "euro_standard"));
  }

  public void preparePod(PodSubmissionRequest request, HttpServletRequest http) {
    var row = requireTrip(request.getTripId(), http, true);
    require(
        request.getShipmentId().toString().equals(row.get("shipment_id").toString()),
        "POD phải khớp vận đơn của chuyến");
    require(
        Set.of("EN_ROUTE", "DELAYED", "COMPLETED").contains(row.get("status"))
            && row.get("start_time") != null
            && row.get("arrived_at") != null
            && Set.of("ARRIVED_AT_DESTINATION", "DELIVERED").contains(row.get("arrival_status")),
        "Chưa có bằng chứng hành trình đến điểm giao");
    require(
        request.getRecipientName() != null && !request.getRecipientName().isBlank(),
        "Cần người nhận thực tế");
    require(
        request.getSignatureUrl() != null && !request.getSignatureUrl().isBlank()
            || request.getPhotoEvidenceUrl() != null && !request.getPhotoEvidenceUrl().isBlank(),
        "Cần bằng chứng giao hàng");
    if (request.getSignatureUrl() != null && !request.getSignatureUrl().isBlank())
      request.setSignatureUrl(
          com.ccadro.document.DocumentValidation.imageDataUrl(request.getSignatureUrl()));
    if (request.getPhotoEvidenceUrl() != null && !request.getPhotoEvidenceUrl().isBlank())
      request.setPhotoEvidenceUrl(
          com.ccadro.document.DocumentValidation.imageDataUrl(request.getPhotoEvidenceUrl()));
    BigDecimal distance = distance(row);
    if (request.getActualDistanceKm() != null)
      require(
          request.getActualDistanceKm().subtract(distance).abs().compareTo(new BigDecimal("0.01"))
              <= 0,
          "Cự ly POD không khớp GPS");
    request.setActualDistanceKm(distance);
    request.setCargoPayloadTons(decimal(row, "cargo_weight_tons"));
    request.setFuelType(required(row, "fuel_type"));
    request.setEuroStandard(required(row, "euro_standard"));
  }

  private BigDecimal distance(Map<String, Object> row) {
    BigDecimal value = decimal(row, "actual_distance_meters");
    require(value.signum() > 0, "Chưa có cự ly GPS thực tế");
    return value.divide(new BigDecimal("1000"));
  }

  private BigDecimal decimal(Map<String, Object> row, String key) {
    Object value = row.get(key);
    require(value != null, "Thiếu dữ liệu nguồn: " + key);
    return new BigDecimal(value.toString());
  }

  private String required(Map<String, Object> row, String key) {
    String value = Objects.toString(row.get(key), "");
    require(!value.isBlank(), "Thiếu dữ liệu nguồn: " + key);
    return value;
  }

  private void require(boolean valid, String message) {
    if (!valid) throw status(HttpStatus.UNPROCESSABLE_ENTITY, message);
  }

  private ResponseStatusException status(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }
}
