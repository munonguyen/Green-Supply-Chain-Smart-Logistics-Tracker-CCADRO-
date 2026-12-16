package com.ccadro.payment.controller;

import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.payment.dto.ApiResponse;
import com.ccadro.payment.service.ContractReviewService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/contracts/{number}/verification")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContractReviewController {
    ContractReviewService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> view(
            @PathVariable String number, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.view(number, caller.username(), caller.scope()));
    }

    @GetMapping("/document")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<String> document(@PathVariable String number, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.document(number, caller.username(), caller.scope()));
    }

    @PostMapping("/invite")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> invite(
            @PathVariable String number, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.invite(number, caller.username(), caller.scope()));
    }

    @PostMapping("/submission")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> submit(
            @PathVariable String number,
            @Valid @RequestBody ContractReviewService.Submission submission,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.submit(number, submission, caller.username(), caller.scope()));
    }

    @PostMapping("/review")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<Map<String, Object>> review(
            @PathVariable String number,
            @Valid @RequestBody ContractReviewService.Decision decision,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.review(number, decision, caller.username(), caller.scope()));
    }

    @GetMapping("/attachment")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<String> attachment(
            @PathVariable String number,
            @RequestParam(defaultValue = "false") boolean authority,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(java.util.Base64.getEncoder()
                .encodeToString(service.attachment(number, authority, caller.username(), caller.scope())));
    }
}
