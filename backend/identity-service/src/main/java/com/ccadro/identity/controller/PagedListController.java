package com.ccadro.identity.controller;

import java.util.*;

import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.response.*;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.IdentityListQueryService;
import com.ccadro.pagination.*;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PagedListController {
    IdentityListQueryService queries;

    @GetMapping("/users/page")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public PageEnvelope<?> users(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String accountType,
            @RequestParam(required = false) UUID companyId,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return PageEnvelope.of(queries.users(input, status, role, accountType, companyId, caller));
    }

    @GetMapping("/companies/page")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public PageEnvelope<PageResult<CompanyResponse>> companies(
            @ModelAttribute PageInput input, @RequestParam(required = false) String kycStatus) {
        return PageEnvelope.of(queries.companies(input, kycStatus));
    }

    @GetMapping("/branches/page")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public PageEnvelope<PageResult<BranchResponse>> branches(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String status) {
        return PageEnvelope.of(queries.branches(input, region, status));
    }

    @GetMapping("/staff/page")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public PageEnvelope<PageResult<StaffProfileResponse>> staff(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) String roleCodes,
            @RequestParam(required = false) String staffCategory,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) String status) {
        return PageEnvelope.of(
                queries.staff(input, roleCode, roleCodes, staffCategory, verificationStatus, branchId, status));
    }

    @GetMapping("/companies/onboarding/page")
    @PreAuthorize(IdentityAccess.ADMIN)
    public PageEnvelope<PageResult<Map<String, Object>>> applications(
            @ModelAttribute PageInput input, @RequestParam(required = false) String status) {
        return PageEnvelope.of(queries.applications(input, status));
    }

    @GetMapping("/companies/summary")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public PageEnvelope<Map<String, Object>> companySummary() {
        return PageEnvelope.of(queries.companySummary());
    }

    @GetMapping("/users/summary")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public PageEnvelope<Map<String, Object>> userSummary() {
        return PageEnvelope.of(queries.userSummary());
    }

    @GetMapping("/branches/summary")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public PageEnvelope<Map<String, Object>> branchSummary() {
        return PageEnvelope.of(queries.branchSummary());
    }

    @GetMapping("/staff/summary")
    @PreAuthorize(IdentityAccess.AUDIT_DIRECTORY)
    public PageEnvelope<Map<String, Object>> staffSummary(@RequestParam(required = false) String roleCodes) {
        return PageEnvelope.of(queries.staffSummary(roleCodes));
    }

    @GetMapping("/applications/page")
    @PreAuthorize(IdentityAccess.RECRUITMENT)
    public PageEnvelope<PageResult<JobApplicationResponse>> recruitment(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) UUID branchId) {
        return PageEnvelope.of(queries.recruitment(input, status, roleCode, branchId));
    }

    @GetMapping("/auth/hub-accounts/page")
    @PreAuthorize(IdentityAccess.HUB_PAGE_READ)
    public PageEnvelope<PageResult<com.ccadro.identity.dto.response.HubIamAccountResponse>> hubAccounts(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String hubCode,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return PageEnvelope.of(queries.hubAccounts(input, hubCode, caller));
    }

    @GetMapping("/auth/hub-audit-logs/page")
    @PreAuthorize(IdentityAccess.HUB_PAGE_READ)
    public PageEnvelope<PageResult<HubAuthAuditLog>> hubLogs(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String hubCode,
            @AuthenticationPrincipal IdentityPrincipal caller) {
        return PageEnvelope.of(queries.hubLogs(input, hubCode, caller));
    }
}
