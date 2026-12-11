package com.ccadro.carbon.ledger;

import com.ccadro.carbon.dto.ApiResponse;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/carbon/ledger")
public class LedgerController {
  private final MeasuredLedgerService service;

  public LedgerController(MeasuredLedgerService service) {
    this.service = service;
  }

  @PostMapping("/factors")
  public ApiResponse<Map<String, Object>> factor(
      @Valid @RequestBody LedgerDtos.Factor data,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.submitFactor(data, actor, scope));
  }

  @PostMapping("/trips/{tripId}/operations")
  public ApiResponse<Map<String, Object>> operations(
      @PathVariable UUID tripId,
      @Valid @RequestBody LedgerDtos.Operations data,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.submitOperations(tripId, data, actor, scope));
  }

  @PostMapping("/trips/{tripId}/electricity")
  public ApiResponse<Map<String, Object>> electricity(
      @PathVariable UUID tripId,
      @Valid @RequestBody LedgerDtos.Electricity data,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.submitElectricity(tripId, data, actor, scope));
  }

  @PostMapping("/evidence/{id}/review")
  public ApiResponse<Map<String, Object>> review(
      @PathVariable UUID id,
      @Valid @RequestBody LedgerDtos.Review data,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.review(id, data, actor, scope));
  }

  @PostMapping("/evidence/{id}/withdraw")
  public ApiResponse<Map<String, Object>> withdraw(
      @PathVariable UUID id,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.withdraw(id, actor, scope));
  }

  @GetMapping("/evidence/{id}")
  public ApiResponse<Map<String, Object>> evidence(
      @PathVariable UUID id, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.viewEvidence(id, scope));
  }

  @GetMapping("/evidence")
  public ApiResponse<List<Map<String, Object>>> evidenceList(
      @RequestParam(required = false) UUID tripId, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.listEvidence(tripId, scope));
  }

  @PostMapping("/trips/{tripId}/publish")
  public ApiResponse<Map<String, Object>> publish(
      @PathVariable UUID tripId,
      @Valid @RequestBody LedgerDtos.Publish data,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.publish(tripId, data, actor, scope));
  }

  @GetMapping("/trips/{tripId}")
  public ApiResponse<Map<String, Object>> current(
      @PathVariable UUID tripId, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.current(tripId, scope));
  }

  @GetMapping("/runs/{id}")
  public ApiResponse<Map<String, Object>> run(
      @PathVariable UUID id, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.viewRun(id, scope));
  }

  @GetMapping("/runs/{id}/replay")
  public ApiResponse<Map<String, Object>> replay(
      @PathVariable UUID id, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.replay(id, scope));
  }

  @PostMapping("/reports")
  public ApiResponse<Map<String, Object>> report(
      @RequestHeader("X-Auth-Username") String actor, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.exportReport(actor, scope));
  }

  @GetMapping("/reports/{id}")
  public ApiResponse<Map<String, Object>> report(
      @PathVariable UUID id, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.report(id, scope));
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ApiResponse<Void>> status(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(
            ApiResponse.<Void>builder()
                .code(e.getStatusCode().value())
                .message(e.getReason())
                .build());
  }

  @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  public ApiResponse<Void> conflict() {
    return ApiResponse.<Void>builder()
        .code(409)
        .message("Conflicting evidence version or source; create a new revision or reload")
        .build();
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
  public ApiResponse<Void> invalid(IllegalArgumentException e) {
    return ApiResponse.<Void>builder().code(1400).message(e.getMessage()).build();
  }
}
