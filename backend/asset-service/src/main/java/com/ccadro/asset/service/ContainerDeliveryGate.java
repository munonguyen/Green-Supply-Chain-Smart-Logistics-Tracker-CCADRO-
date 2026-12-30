package com.ccadro.asset.service;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.exception.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Release equipment only after Tracking and the committed, owner-checked POD agree. */
@Component
@RequiredArgsConstructor
public class ContainerDeliveryGate {
  private final JdbcTemplate jdbc;

  public record Delivery(String recipient, String signatureReference) {}

  public Delivery require(Container container, String recipient) {
    var rows =
        jdbc.queryForList(
            """
            SELECT p.recipient_name,p.signature_url,p.photo_evidence_url
            FROM trip t JOIN proof_of_delivery p ON p.trip_id=t.id AND p.shipment_id=t.shipment_id
            WHERE t.shipment_id=? AND t.vehicle_id=? AND t.driver_id=? AND NOT t.is_deleted
              AND t.status='COMPLETED' AND t.start_time IS NOT NULL AND t.arrived_at IS NOT NULL
              AND t.arrival_status='DELIVERED' AND t.actual_distance_meters>0
            """,
            container.getAssignedShipmentId(),
            container.getAssignedVehicleId(),
            container.getAssignedDriverId());
    if (rows.size() != 1 || !recipient.equals(rows.get(0).get("recipient_name")))
      throw new AppException(
          ErrorCode.CONTAINER_CONTROL_CONFLICT,
          "Cần chuyến hoàn tất và biên bản giao hàng đã lưu của đúng xe, tài xế và người nhận");
    var row = rows.get(0);
    String evidence =
        java.util.Objects.toString(
            row.get("signature_url"),
            java.util.Objects.toString(row.get("photo_evidence_url"), ""));
    if (evidence.isBlank())
      throw new AppException(ErrorCode.CONTAINER_CONTROL_CONFLICT, "Thiếu bằng chứng giao hàng");
    try {
      return new Delivery(
          recipient,
          "SHA256:"
              + HexFormat.of()
                  .formatHex(
                      MessageDigest.getInstance("SHA-256")
                          .digest(evidence.getBytes(StandardCharsets.UTF_8))));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
