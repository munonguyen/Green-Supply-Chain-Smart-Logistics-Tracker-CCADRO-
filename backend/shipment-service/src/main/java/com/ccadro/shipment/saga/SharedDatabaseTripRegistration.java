package com.ccadro.shipment.saga;

import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The deployed services share MySQL. Register in the reservation transaction: an HTTP insert in
 * Tracking would wait on this transaction's shipment/vehicle/driver foreign-key locks. A
 * split-database deployment must replace this adapter with an asynchronous outbox handshake.
 */
@Component
@RequiredArgsConstructor
public class SharedDatabaseTripRegistration {
  private final JdbcTemplate jdbc;

  @Transactional(propagation = Propagation.MANDATORY)
  public UUID register(UUID shipment, UUID vehicle, UUID driver, UUID route) {
    // Serializes all callers, including callers other than the dispatch orchestrator.
    jdbc.queryForObject("SELECT id FROM shipment WHERE id=? FOR UPDATE", String.class, shipment);
    var existing =
        jdbc.queryForList(
            "SELECT id,status,start_time,is_deleted FROM trip WHERE shipment_id=? FOR UPDATE",
            shipment);
    if (existing.size() > 1)
      throw invalid("Có nhiều chuyến cho cùng vận đơn; cần đối soát dữ liệu");
    if (!existing.isEmpty()) {
      var row = existing.get(0);
      if (!"SCHEDULED".equals(row.get("status"))
          || row.get("start_time") != null
          || Boolean.TRUE.equals(row.get("is_deleted")))
        throw invalid("Không thể ghi đè chuyến đã khởi hành hoặc đã xóa");
      UUID id = UUID.fromString(row.get("id").toString());
      jdbc.update(
          "UPDATE trip SET"
              + " vehicle_id=?,driver_id=?,active_route_version_id=?,updated_at=CURRENT_TIMESTAMP(6)"
              + " WHERE id=?",
          vehicle,
          driver,
          route,
          id);
      return id;
    }
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO"
            + " trip(id,trip_code,shipment_id,vehicle_id,driver_id,active_route_version_id,status)"
            + " VALUES(?,?,?,?,?,?,'SCHEDULED')",
        id,
        "TRIP-" + id,
        shipment,
        vehicle,
        driver,
        route);
    return id;
  }

  private AppException invalid(String message) {
    return new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, message);
  }
}
