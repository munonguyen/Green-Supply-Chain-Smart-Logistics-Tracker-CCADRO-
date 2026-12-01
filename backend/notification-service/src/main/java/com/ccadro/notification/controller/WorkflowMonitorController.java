package com.ccadro.notification.controller;

import com.ccadro.notification.dto.ApiResponse;
import com.ccadro.notification.service.WorkflowMonitorService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications/workflow-monitor")
@RequiredArgsConstructor
public class WorkflowMonitorController {
  private final WorkflowMonitorService service;

  @GetMapping
  public ApiResponse<Map<String, Object>> snapshot(@RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.<Map<String, Object>>builder().result(service.snapshot(scope)).build();
  }
}
