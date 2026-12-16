package com.ccadro.identity.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.CompanyApplicationService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/companies/onboarding")
@RequiredArgsConstructor
@PreAuthorize(IdentityAccess.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CompanyApplicationController {
    CompanyApplicationService service;

    @GetMapping("/me")
    @PreAuthorize(IdentityAccess.COMPANY_SELF_READ)
    public ApiResponse<Map<String, Object>> mine(@AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.mine(caller.username()))
                .build();
    }

    @PostMapping("/me")
    @PreAuthorize(IdentityAccess.COMPANY_SELF_WRITE)
    public ApiResponse<Map<String, Object>> submit(
            @Valid @RequestBody CompanyApplicationService.Application request,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.submit(caller.username(), request))
                .build();
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> pending() {
        return ApiResponse.<List<Map<String, Object>>>builder()
                .result(service.pending())
                .build();
    }

    @PostMapping("/{id}/review")
    public ApiResponse<Map<String, Object>> review(
            @PathVariable UUID id,
            @Valid @RequestBody CompanyApplicationService.Decision request,
            @AuthenticationPrincipal IdentityPrincipal caller)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.review(id, caller.username(), request))
                .build();
    }

    @GetMapping("/{id}/attachment")
    public ApiResponse<String> attachment(
            @PathVariable UUID id, @RequestParam(defaultValue = "false") boolean authority) {
        return ApiResponse.<String>builder()
                .result(service.attachment(id, authority))
                .build();
    }
}
