package com.ccadro.asset.controller;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.asset.service.QualityReviewService;
import com.ccadro.pagination.*;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/assets/quality-reviews")
public class QualityReviewController {
    private final QualityReviewService service;

    private void requireReviewer(String scope) {
        if (scope == null || Arrays.stream(scope.split("\\s+"))
            .noneMatch(Set.of("ROLE_ADMIN", "ROLE_REVIEWER")::contains))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ nhân viên kiểm duyệt hoặc quản trị được xử lý đánh giá");
    }

    @GetMapping("/page")
    public PageEnvelope<PageResult<QualityReviewResponse>> list(
        @ModelAttribute PageInput input, @RequestParam(required = false) String status,
        @RequestHeader(value = "X-Auth-Scope", required = false) String scope) {
        requireReviewer(scope);
        return PageEnvelope.of(service.list(input, status));
    }

    @PatchMapping("/{id}/handling")
    public ApiResponse<QualityReviewResponse> handle(@PathVariable UUID id,
        @Valid @RequestBody QualityReviewHandlingRequest request,
        @RequestHeader(value = "X-Auth-Scope", required = false) String scope,
        @RequestHeader(value = "X-Auth-Username", required = false) String username) {
        requireReviewer(scope);
        return ApiResponse.success("Đã lưu kết quả xử lý đánh giá", service.handle(id, request, username));
    }
}
