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
  private final com.ccadro.document.DocumentTickets tickets;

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
  @GetMapping("/private-link")
  public ApiResponse<Map<String,Object>> privateLink(@PathVariable String number,
      @RequestParam(defaultValue="ISSUED") String kind,
      @RequestHeader("X-Auth-Username") String actor, @RequestHeader("X-Auth-Scope") String scope) {
    byte[] bytes = privateBytes(number, kind, actor, scope);
    var link = tickets.issue("CONTRACT_" + kind, number, bytes, actor);
    return ApiResponse.success(Map.of("ticket", link.ticket(), "expiresAt", link.expiresAt(), "sha256", link.sha256()));
  }

  @GetMapping("/private-document")
  public ResponseEntity<byte[]> privateDocument(@PathVariable String number,
      @RequestParam(defaultValue="ISSUED") String kind, @RequestParam String ticket,
      @RequestHeader("X-Auth-Username") String actor, @RequestHeader("X-Auth-Scope") String scope) {
    byte[] bytes = privateBytes(number, kind, actor, scope); // Recheck current ownership on every download.
    tickets.verify(ticket, "CONTRACT_" + kind, number, bytes, actor);
    return tickets.pdfResponse(bytes);
  }

  private byte[] privateBytes(String number, String kind, String actor, String scope) {
    return switch (kind) {
      case "ISSUED" -> java.util.Base64.getDecoder().decode(service.document(number, actor, scope));
      case "SIGNED" -> service.attachment(number, false, actor, scope);
      case "AUTHORITY" -> service.attachment(number, true, actor, scope);
      default -> throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại tài liệu không hợp lệ");
    };
  }

}
