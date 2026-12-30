package com.ccadro.identity.controller;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.service.AdminDataService;
import com.ccadro.identity.util.CallerAuthUtils;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/system")
public class AdminDataController {

    private final AdminDataService adminDataService;

    @GetMapping("/data")
    public ApiResponse<Map<String, Object>> inventory(
            @RequestHeader(value = "X-Auth-Scope", required = false) String scope) {
        CallerAuthUtils.requireAdmin(scope, "Chỉ ADMIN được kiểm tra dữ liệu nội bộ");
        return ApiResponse.success(adminDataService.inventory());
    }
}
