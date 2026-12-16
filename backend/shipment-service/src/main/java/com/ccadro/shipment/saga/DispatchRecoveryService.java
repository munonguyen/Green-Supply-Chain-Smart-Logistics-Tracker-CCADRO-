package com.ccadro.shipment.saga;

import java.time.Instant;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.shipment.repository.*;

import lombok.RequiredArgsConstructor;

/** Explicit reconciliation of interrupted dispatches; never releases reserved assets. */
@Service
@RequiredArgsConstructor
public class DispatchRecoveryService {
    private final ShipmentRepository shipments;
    private final DispatchOrderRepository orders;
    private final SagaStateLogRepository sagas;
    private final JdbcTemplate jdbc;

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void recover(String code, String actor, String scope, String reason) {
        if (actor == null
                || scope == null
                || !Arrays.asList(scope.split("\\s+")).contains("ROLE_ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (reason == null || reason.strip().length() < 10 || reason.length() > 500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ghi căn cứ đối soát 10–500 ký tự");
        var ids = jdbc.queryForList("SELECT shipment_id FROM dispatch_order WHERE dispatch_code=?", String.class, code);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        shipments
                .findForDispatch(UUID.fromString(ids.get(0)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var order = orders.findByDispatchCode(code).orElseThrow();
        var saga = sagas.findFirstByShipmentIdOrderByCreatedAtDesc(order.getShipmentId())
                .orElseThrow();
        if (!"PROCESSING".equals(order.getStatus())
                || !Set.of("STARTED", "RECOVERY_REQUIRED").contains(saga.getSagaStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lệnh không ở trạng thái cần phục hồi");
        Instant now = Instant.now();
        Instant until = saga.getClaimExpiresAt() != null
                ? saga.getClaimExpiresAt()
                : saga.getUpdatedAt().plusSeconds(120);
        if ("STARTED".equals(saga.getSagaStatus()) && until.isAfter(now))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lượt điều phối vẫn còn hiệu lực");
        Integer hidden = jdbc.queryForObject(
                "SELECT COUNT(*) FROM trip WHERE shipment_id=? AND is_deleted", Integer.class, order.getShipmentId());
        if (hidden != null && hidden > 0)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Chuyến cũ đã bị ẩn; cần đối soát trước khi phục hồi lệnh");
        var trips = jdbc.queryForList(
                "SELECT id,vehicle_id,driver_id,active_route_version_id,status FROM trip WHERE" + " shipment_id=?",
                order.getShipmentId());
        if (trips.size() > 1
                || trips.stream()
                        .anyMatch(t -> !order.getVehicleId()
                                        .toString()
                                        .equals(t.get("vehicle_id").toString())
                                || !order.getDriverId()
                                        .toString()
                                        .equals(t.get("driver_id").toString())
                                || !"SCHEDULED".equals(t.get("status"))
                                || (order.getAssignedRouteVersionId() != null
                                        && !order.getAssignedRouteVersionId()
                                                .toString()
                                                .equals(Objects.toString(t.get("active_route_version_id"), "")))))
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Trip không khớp lệnh gốc; cần xử lý đối soát thủ công");
        saga.setClaimToken(UUID.randomUUID());
        saga.setClaimExpiresAt(null);
        saga.setSagaStatus("RECOVERY_REQUIRED");
        saga.setUpdatedAt(now);
        saga.setFailureReason("ADMIN reconciled interrupted dispatch; resume the same code");
        sagas.save(saga);
        jdbc.update(
                "INSERT INTO"
                        + " dispatch_recovery_audit(id,saga_id,dispatch_code,actor,reason,observed_trip_id)"
                        + " VALUES(?,?,?,?,?,?)",
                UUID.randomUUID().toString(),
                saga.getId().toString(),
                code,
                actor,
                reason.strip(),
                trips.isEmpty() ? null : trips.get(0).get("id"));
    }
}
