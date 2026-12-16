package com.ccadro.identity.service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.ccadro.identity.dto.request.RoleRequest;
import com.ccadro.identity.dto.response.RoleResponse;
import com.ccadro.identity.entity.BusinessRole;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.mapper.RoleMapper;
import com.ccadro.identity.repository.RoleRepository;

import lombok.RequiredArgsConstructor;

/** Five assignable roles. Existing specialist accounts are not silently granted broader access. */
@Service
@RequiredArgsConstructor
public class RoleService {
    private final RoleRepository roleRepository;
    private final RoleMapper roleMapper;

    public RoleResponse create(RoleRequest request) {
        throw fixedRoles();
    }

    public List<RoleResponse> getAll() {
        return roleRepository.findAll().stream()
                .filter(role -> BusinessRole.isCoreProfile(role.getName()))
                .map(roleMapper::toResponse)
                .toList();
    }

    public Map<BusinessRole, List<RoleResponse>> businessCatalogue() {
        var groups = new EnumMap<BusinessRole, List<RoleResponse>>(BusinessRole.class);
        List<RoleResponse> roles = getAll();
        for (BusinessRole role : BusinessRole.values()) {
            groups.put(
                    role,
                    roles.stream()
                            .filter(row -> row.getName().equals(role.name()))
                            .toList());
        }
        return groups;
    }

    public void delete(String role) {
        throw fixedRoles();
    }

    private AppException fixedRoles() {
        return new AppException(
                ErrorCode.UNAUTHORIZED,
                "Hệ thống dùng năm vai trò cố định ADMIN, OPERATOR, REVIEWER, DRIVER, CUSTOMER; không sửa danh mục vai trò.");
    }
}
