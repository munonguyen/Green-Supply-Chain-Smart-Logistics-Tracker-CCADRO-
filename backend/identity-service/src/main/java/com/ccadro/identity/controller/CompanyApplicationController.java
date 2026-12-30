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
  private final com.ccadro.document.DocumentTickets tickets;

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
  @GetMapping("/{id}/private-link")
  public ApiResponse<com.ccadro.document.DocumentTickets.Link> privateLink(@PathVariable UUID id,
      @RequestParam(defaultValue="false") boolean authority,
      @RequestHeader("X-Auth-Username") String actor, @RequestHeader("X-Auth-Scope") String scope) {
    byte[] bytes = Base64.getDecoder().decode(service.attachment(id, authority, scope));
    return ApiResponse.<com.ccadro.document.DocumentTickets.Link>builder().result(tickets.issue("KYC_" + authority, id.toString(), bytes, actor)).build();
  }

  @GetMapping("/{id}/private-document")
  public org.springframework.http.ResponseEntity<byte[]> privateDocument(@PathVariable UUID id,
      @RequestParam(defaultValue="false") boolean authority, @RequestParam String ticket,
      @RequestHeader("X-Auth-Username") String actor, @RequestHeader("X-Auth-Scope") String scope) {
    byte[] bytes = Base64.getDecoder().decode(service.attachment(id, authority, scope));
    tickets.verify(ticket, "KYC_" + authority, id.toString(), bytes, actor);
    return tickets.pdfResponse(bytes);
  }

}
