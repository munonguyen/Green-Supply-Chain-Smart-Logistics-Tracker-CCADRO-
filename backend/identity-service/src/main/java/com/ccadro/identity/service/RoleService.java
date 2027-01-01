package com.ccadro.identity.service;

import com.ccadro.identity.dto.request.RoleRequest;
import com.ccadro.identity.dto.response.RoleResponse;
import com.ccadro.identity.entity.Permission;
import com.ccadro.identity.entity.Role;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.mapper.RoleMapper;
import com.ccadro.identity.repository.PermissionRepository;
import com.ccadro.identity.repository.RoleRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import com.ccadro.identity.entity.BusinessRole;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RoleService {
    com.ccadro.cache.CatalogCache catalogCache;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;
    RoleMapper roleMapper;

    @org.springframework.transaction.annotation.Transactional
    public RoleResponse create(RoleRequest request) {
        String normalizedName = request.getName().trim().toUpperCase(Locale.ROOT);
        if (BusinessRole.forProfile(normalizedName) == null) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT,
                    "Không có hồ sơ phân quyền tương ứng với " + normalizedName
            );
        }

        Role role = roleMapper.toEntity(request);
        role.setName(normalizedName);
        role.setSystemFixed(true);

        if (request.getPermissions() != null && !request.getPermissions().isEmpty()) {
            List<Permission> permissions = permissionRepository.findAllById(request.getPermissions());
            role.setPermissions(new HashSet<>(permissions));
        }

        role = roleRepository.save(role);
        catalogCache.invalidateAfterCommit("roles");
        catalogCache.invalidateAfterCommit("permissions");
        return roleMapper.toResponse(role);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    public List<RoleResponse> getAll() {
        return catalogCache.getList("roles", RoleResponse.class, () -> roleRepository.findAll().stream().map(roleMapper::toResponse).toList());
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Map<BusinessRole, List<RoleResponse>> businessCatalogue() {
        var groups = new EnumMap<BusinessRole, List<RoleResponse>>(BusinessRole.class);
        for (BusinessRole group : BusinessRole.values()) groups.put(group, new ArrayList<>());
        for (RoleResponse profile : getAll()) {
            if (profile.getBusinessRole() != null) groups.get(profile.getBusinessRole()).add(profile);
        }
        return groups;
    }

    @org.springframework.transaction.annotation.Transactional
    public void delete(String role) {
        String normalizedName = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (BusinessRole.forProfile(normalizedName) != null) {
            throw new AppException(
                    ErrorCode.UNAUTHORIZED,
                    "Không thể xóa vai trò cố định của hệ thống: " + normalizedName
            );
        }
        roleRepository.deleteById(normalizedName);
        catalogCache.invalidateAfterCommit("roles");
        catalogCache.invalidateAfterCommit("permissions");
    }
}

