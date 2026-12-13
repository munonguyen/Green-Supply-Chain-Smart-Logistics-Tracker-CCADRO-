package com.ccadro.notification.controller;

import com.ccadro.messaging.JdbcRelayQueue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Publication replay only. This API never resets provider delivery/finance state. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications/relay")
public class RelayRecoveryController {
  private final JdbcRelayQueue queue;
  private final JdbcTemplate jdbc;

  private static void admin(String scope) {
    if (scope == null
        || Arrays.stream(scope.split("\\s+"))
            .noneMatch(s -> s.equals("ADMIN") || s.equals("ROLE_ADMIN")))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  }

  @GetMapping("/failed")
  public Map<String, Object> failed(@RequestHeader("X-Auth-Scope") String scope) {
    admin(scope);
    var rows =
        jdbc.queryForList(
            "SELECT id,aggregate_type,event_type,status,retry_count,last_error,created_at FROM"
                + " outbox_event WHERE aggregate_type IN"
                + " ('DISPATCH_ORDER','TRACKING_ALERT','INCIDENT_ALERT') AND status='FAILED_DLQ'"
                + " ORDER BY created_at,id LIMIT 50");
    return Map.of("code", 1000, "result", rows);
  }

  public record Retry(@NotBlank @Size(max = 500) String reason) {}

  @PostMapping("/{kind}/{id}/retry")
  public Map<String, Object> retry(
      @PathVariable String kind,
      @PathVariable UUID id,
      @RequestHeader("X-Auth-Scope") String scope,
      @RequestHeader("X-Auth-Username") String actor,
      @Valid @RequestBody Retry request) {
    admin(scope);
    JdbcRelayQueue.Queue owned =
        switch (kind) {
          case "DISPATCH_ORDER" -> JdbcRelayQueue.Queue.SHIPMENT;
          case "TRACKING_ALERT" -> JdbcRelayQueue.Queue.TRACKING_ALERT;
          case "INCIDENT_ALERT" -> JdbcRelayQueue.Queue.INCIDENT_ALERT;
          default ->
              throw new ResponseStatusException(
                  HttpStatus.BAD_REQUEST, "Loại sự kiện không hợp lệ");
        };
    boolean changed =
        queue.retryFailed(
            owned,
            id.toString(),
            () ->
                jdbc.update(
                    "INSERT INTO relay_retry_audit(id,event_id,queue_name,actor,reason)"
                        + " VALUES(?,?,?,?,?)",
                    UUID.randomUUID().toString(),
                    id.toString(),
                    kind,
                    actor,
                    request.reason().trim()));
    if (!changed)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Chỉ phát lại bản ghi lỗi đúng loại sự kiện");
    return Map.of(
        "code", 1000, "message", "Đã xếp hàng phát lại; chưa đồng nghĩa bên nhận đã xử lý");
  }
}
