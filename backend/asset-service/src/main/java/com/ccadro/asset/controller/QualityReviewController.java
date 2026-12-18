package com.ccadro.asset.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.asset.service.QualityReviewService;
import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/assets/quality-reviews")
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class QualityReviewController {
    QualityReviewService service;

    @GetMapping("/page")
    @PreAuthorize(ServicePermissions.REVIEWER)
    public PageEnvelope<PageResult<QualityReviewResponse>> list(
            @ModelAttribute PageInput input, @RequestParam(required = false) String status) {
        return PageEnvelope.of(service.list(input, status));
    }

    @PatchMapping("/{id}/handling")
    @PreAuthorize(ServicePermissions.REVIEWER)
    public ApiResponse<QualityReviewResponse> handle(
            @PathVariable UUID id,
            @Valid @RequestBody QualityReviewHandlingRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã lưu kết quả xử lý đánh giá", service.handle(id, request, caller.username()));
    }
}
