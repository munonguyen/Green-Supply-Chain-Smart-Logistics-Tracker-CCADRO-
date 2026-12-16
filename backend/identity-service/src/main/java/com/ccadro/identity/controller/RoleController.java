package com.ccadro.identity.controller;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.dto.request.RoleRequest;
import com.ccadro.identity.dto.response.RoleResponse;
import com.ccadro.identity.entity.BusinessRole;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.service.RoleService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "Role Management", description = "Quản lý vai trò (Roles) và ma trận quyền hạn")
@PreAuthorize(IdentityAccess.ADMIN)
public class RoleController {
    RoleService roleService;

    @PostMapping
    @Operation(
            summary = "Danh mục vai trò cố định",
            description = "Không hỗ trợ tạo hoặc sửa vai trò; cấp một trong năm vai trò cho tài khoản")
    public ApiResponse<RoleResponse> create(@RequestBody @Valid RoleRequest request) {
        return ApiResponse.success(roleService.create(request));
    }

    @GetMapping
    @Operation(
            summary = "Lấy danh sách Roles",
            description = "Tra cứu năm vai trò cấp cho tài khoản mới và quyền đi kèm")
    public ApiResponse<List<RoleResponse>> getAll() {
        return ApiResponse.success(roleService.getAll());
    }

    @GetMapping("/business")
    @Operation(summary = "Năm vai trò cố định, mỗi nhóm có một lựa chọn")
    public ApiResponse<Map<BusinessRole, List<RoleResponse>>> businessCatalogue() {
        return ApiResponse.success(roleService.businessCatalogue());
    }

    @DeleteMapping("/{role}")
    @Operation(summary = "Xóa Role", description = "Xóa vai trò khỏi hệ thống")
    public ApiResponse<Void> delete(@PathVariable String role) {
        roleService.delete(role);
        return ApiResponse.success(null);
    }
}
