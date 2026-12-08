package com.ccadro.notification.controller;

import com.ccadro.notification.dto.ApiResponse;
import com.ccadro.notification.service.BusinessEmailService;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications/email-jobs")
@RequiredArgsConstructor
public class BusinessEmailController {
  private final BusinessEmailService service;

  @GetMapping
  public ApiResponse<Map<String, Object>> jobs(@RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.<Map<String, Object>>builder().result(service.jobs(scope)).build();
  }

  @PostMapping("/{id}/retry")
  public ApiResponse<String> retry(
      @PathVariable UUID id,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope,
      @Valid @RequestBody BusinessEmailService.Retry request) {
    service.retry(id, actor, scope, request);
    return ApiResponse.<String>builder().result("Đã xếp hàng gửi lại sau đối soát").build();
  }
}
