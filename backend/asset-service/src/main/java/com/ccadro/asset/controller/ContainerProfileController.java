package com.ccadro.asset.controller;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerProfileUpdateRequest;
import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.service.ContainerProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assets/containers")
@RequiredArgsConstructor
public class ContainerProfileController {

    private final ContainerProfileService containerProfileService;

    @PutMapping("/{code}/profile")
    public ApiResponse<ContainerResponse> update(
            @PathVariable String code,
            @Valid @RequestBody ContainerProfileUpdateRequest request,
            @RequestHeader(value = "X-Auth-Scope", required = false) String scope,
            @RequestHeader(value = "X-Auth-Username", required = false) String username) {
        if (username == null || username.isBlank() || !ContainerOperationsAccess.allows(scope)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return ApiResponse.success(
                "Đã lưu hồ sơ container", containerProfileService.updateProfile(code, request, username));
    }
}
