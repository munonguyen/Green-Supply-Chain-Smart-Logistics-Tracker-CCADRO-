package com.ccadro.identity.controller;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.service.CompanyApplicationService;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies/onboarding")
@RequiredArgsConstructor
public class CompanyApplicationController {
  private final CompanyApplicationService service;

  @GetMapping("/me")
  public ApiResponse<Map<String, Object>> mine(@RequestHeader("X-Auth-Username") String actor) {
    return ApiResponse.<Map<String, Object>>builder().result(service.mine(actor)).build();
  }

  @PostMapping("/me")
  public ApiResponse<Map<String, Object>> submit(
      @RequestHeader("X-Auth-Username") String actor,
      @Valid @RequestBody CompanyApplicationService.Application request) {
    return ApiResponse.<Map<String, Object>>builder()
        .result(service.submit(actor, request))
        .build();
  }

  @GetMapping
  public ApiResponse<List<Map<String, Object>>> pending(
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.<List<Map<String, Object>>>builder().result(service.pending(scope)).build();
  }

  @PostMapping("/{id}/review")
  public ApiResponse<Map<String, Object>> review(
      @PathVariable UUID id,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope,
      @Valid @RequestBody CompanyApplicationService.Decision request)
      throws Exception {
    return ApiResponse.<Map<String, Object>>builder()
        .result(service.review(id, actor, scope, request))
        .build();
  }

  @GetMapping("/{id}/attachment")
  public ApiResponse<String> attachment(
      @PathVariable UUID id,
      @RequestParam(defaultValue = "false") boolean authority,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.<String>builder().result(service.attachment(id, authority, scope)).build();
  }
}
