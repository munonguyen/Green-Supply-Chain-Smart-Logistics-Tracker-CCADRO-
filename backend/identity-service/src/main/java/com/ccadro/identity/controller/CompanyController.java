package com.ccadro.identity.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.CompanyRequest;
import com.ccadro.identity.dto.response.CompanyResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.service.CompanyService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Company & Partner Governance",
        description = "Quản lý hồ sơ doanh nghiệp B2B, đối tác 3PL, mã số thuế & hạn mức Net-30")
@PreAuthorize(IdentityAccess.ADMIN)
public class CompanyController {

    CompanyService companyService;

    @GetMapping
    @Operation(summary = "Danh sách doanh nghiệp đối tác / công ty (Tìm kiếm ?q= & lọc xóa mềm)")
    @PreAuthorize(IdentityAccess.DIRECTORY)
    public ApiResponse<List<CompanyResponse>> getCompanies(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(companyService.getCompanies(q, includeDeleted));
    }

    @PostMapping
    @Operation(summary = "Tạo mới hồ sơ doanh nghiệp / đối tác B2B")
    public ApiResponse<CompanyResponse> createCompany(@Valid @RequestBody CompanyRequest request) {
        return ApiResponse.success("Đã tạo hồ sơ doanh nghiệp thành công", companyService.createCompany(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật thông tin pháp lý, MST, hạn mức & KYC của doanh nghiệp")
    public ApiResponse<CompanyResponse> updateCompany(
            @PathVariable UUID id, @Valid @RequestBody CompanyRequest request) {
        return ApiResponse.success("Đã cập nhật hồ sơ doanh nghiệp", companyService.updateCompany(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm hồ sơ công ty")
    public ApiResponse<CompanyResponse> softDeleteCompany(
            @PathVariable UUID id, @AuthenticationPrincipal IdentityPrincipal caller) {
        return ApiResponse.success("Đã xóa mềm doanh nghiệp", companyService.softDeleteCompany(id, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Khôi phục hồ sơ công ty đã xóa mềm")
    public ApiResponse<CompanyResponse> restoreCompany(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục doanh nghiệp", companyService.restoreCompany(id));
    }
}
