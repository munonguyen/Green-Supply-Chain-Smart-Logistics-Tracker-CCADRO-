package com.ccadro.payment.controller;

import com.ccadro.payment.dto.ApiResponse;
import com.ccadro.payment.service.ContractReviewService;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/contracts/{number}/verification")
@RequiredArgsConstructor
public class ContractReviewController {
  private final ContractReviewService service;

  @GetMapping
  public ApiResponse<Map<String, Object>> view(
      @PathVariable String number,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.view(number, actor, scope));
  }

  @GetMapping("/document")
  public ApiResponse<String> document(
      @PathVariable String number,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.document(number, actor, scope));
  }

  @PostMapping("/invite")
  public ApiResponse<Map<String, Object>> invite(
      @PathVariable String number,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.invite(number, actor, scope));
  }

  @PostMapping("/submission")
  public ApiResponse<Map<String, Object>> submit(
      @PathVariable String number,
      @Valid @RequestBody ContractReviewService.Submission submission,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.submit(number, submission, actor, scope));
  }

  @PostMapping("/review")
  public ApiResponse<Map<String, Object>> review(
      @PathVariable String number,
      @Valid @RequestBody ContractReviewService.Decision decision,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(service.review(number, decision, actor, scope));
  }

  @GetMapping("/attachment")
  public ApiResponse<String> attachment(
      @PathVariable String number,
      @RequestParam(defaultValue = "false") boolean authority,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    return ApiResponse.success(
        java.util.Base64.getEncoder()
            .encodeToString(service.attachment(number, authority, actor, scope)));
  }
}
