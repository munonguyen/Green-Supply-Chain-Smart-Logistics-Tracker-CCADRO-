package com.ccadro.carbon.energy;

import com.ccadro.carbon.dto.ApiResponse;
import com.ccadro.pagination.*;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/carbon/energy")
public class EnergyController {
  private final EnergyService service;

  public EnergyController(EnergyService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> overview(@RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.overview(scope));
  }

  @GetMapping("/observations/page")
  public PageEnvelope<PageResult<Map<String, Object>>> observations(
      @RequestHeader("X-Auth-Scope") String scope,
      @ModelAttribute PageInput input,
      @RequestParam(required = false) UUID tripId) {
    return PageEnvelope.of(service.observations(scope, input, tripId));
  }

  @GetMapping("/profiles/page")
  public PageEnvelope<PageResult<Map<String, Object>>> profiles(
      @RequestHeader("X-Auth-Scope") String scope, @ModelAttribute PageInput input) {
    return PageEnvelope.of(service.profiles(scope, input));
  }

  @GetMapping("/observations/{id}")
  public ApiResponse<Map<String, Object>> observation(
      @PathVariable UUID id, @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.observationView(id, scope));
  }

  @PostMapping("/profiles/{vehicleId}")
  public ApiResponse<Map<String, Object>> profile(
      @PathVariable UUID vehicleId,
      @Valid @RequestBody EnergyDtos.SaveProfile request,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.saveProfile(vehicleId, request, actor, scope));
  }

  @PostMapping("/estimate")
  public ApiResponse<Map<String, Object>> estimate(
      @Valid @RequestBody EnergyDtos.Estimate request,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.estimate(request, scope));
  }

  @PostMapping("/observations")
  public ApiResponse<Map<String, Object>> observe(
      @Valid @RequestBody EnergyDtos.Observation request,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.observe(request, actor, scope));
  }

  @PostMapping("/observations/{id}/review")
  public ApiResponse<Map<String, Object>> review(
      @PathVariable UUID id,
      @Valid @RequestBody EnergyDtos.Review request,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.review(id, request, actor, scope));
  }

  @PostMapping("/profiles/{id}/validate")
  public ApiResponse<Map<String, Object>> validate(
      @PathVariable UUID id,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.validate(id, actor, scope));
  }

  @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
  public org.springframework.http.ResponseEntity<ApiResponse<Void>> status(
      org.springframework.web.server.ResponseStatusException error) {
    return org.springframework.http.ResponseEntity.status(error.getStatusCode())
        .body(
            ApiResponse.<Void>builder()
                .code(error.getStatusCode().value())
                .message(error.getReason())
                .build());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY)
  public ApiResponse<Void> invalid(IllegalArgumentException error) {
    return ApiResponse.<Void>builder().code(1400).message(error.getMessage()).build();
  }
}
