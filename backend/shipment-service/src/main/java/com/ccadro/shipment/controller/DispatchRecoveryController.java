package com.ccadro.shipment.controller;

import com.ccadro.shipment.saga.DispatchRecoveryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/shipments/dispatch")
public class DispatchRecoveryController {
  private final DispatchRecoveryService recovery;

  public record Request(@NotBlank @Size(min = 10, max = 500) String evidenceReference) {}

  @PostMapping("/{code}/recover")
  public Map<String, Object> recover(
      @PathVariable String code,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope,
      @Valid @RequestBody Request request) {
    recovery.recover(code, actor, scope, request.evidenceReference());
    return Map.of("code", 1000, "message", "Đã đối soát; gửi lại cùng mã điều phối để tiếp tục");
  }
}
