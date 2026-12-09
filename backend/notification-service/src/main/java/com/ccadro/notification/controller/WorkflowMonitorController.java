package com.ccadro.notification.controller;

import com.ccadro.notification.dto.ApiResponse;
import com.ccadro.notification.service.WorkflowMonitorService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RestController
@RequestMapping("/api/v1/notifications/workflow-monitor")
@RequiredArgsConstructor
public class WorkflowMonitorController {
  private final WorkflowMonitorService service;

  @GetMapping
  public ApiResponse<Map<String, Object>> snapshot(@RequestHeader("X-Auth-Scope") String scope,@RequestParam(defaultValue="false")boolean summaryOnly) {
    return ApiResponse.<Map<String, Object>>builder().result(service.snapshot(scope,!summaryOnly)).build();
  }
  @GetMapping("/findings/page")
  public com.ccadro.pagination.PageEnvelope<com.ccadro.pagination.PageResult<Map<String,Object>>> findings(@RequestHeader("X-Auth-Scope")String scope,@ModelAttribute com.ccadro.pagination.PageInput input,@RequestParam(required=false)String severity){return com.ccadro.pagination.PageEnvelope.of(service.findings(scope,input,severity));}

}
