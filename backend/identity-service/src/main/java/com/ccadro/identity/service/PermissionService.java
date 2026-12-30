package com.ccadro.identity.service;

import com.ccadro.identity.dto.request.PermissionRequest;
import com.ccadro.identity.dto.response.PermissionResponse;
import com.ccadro.identity.entity.Permission;
import com.ccadro.identity.mapper.PermissionMapper;
import com.ccadro.identity.repository.PermissionRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PermissionService {
    com.ccadro.cache.CatalogCache catalogCache;
    PermissionRepository permissionRepository;
    PermissionMapper permissionMapper;

    @org.springframework.transaction.annotation.Transactional
    public PermissionResponse create(PermissionRequest request) {
        Permission permission = permissionMapper.toEntity(request);
        permission = permissionRepository.save(permission);
        catalogCache.invalidateAfterCommit("roles");
        catalogCache.invalidateAfterCommit("permissions");
        return permissionMapper.toResponse(permission);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    public List<PermissionResponse> getAll() {
        return catalogCache.getList("permissions", PermissionResponse.class, () -> permissionRepository.findAll().stream().map(permissionMapper::toResponse).toList());
    }

    @org.springframework.transaction.annotation.Transactional
    public void delete(String permission) {
        permissionRepository.deleteById(permission);
        catalogCache.invalidateAfterCommit("roles");
        catalogCache.invalidateAfterCommit("permissions");
    }
}

