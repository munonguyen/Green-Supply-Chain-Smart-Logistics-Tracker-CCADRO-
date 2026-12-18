package com.ccadro.identity.repository.criteria;

import java.util.List;
import java.util.UUID;

/** An explicit business-role selection overrides the optional individual role filter. */
public record UserListCriteria(
        String status, String role, List<String> allowedRoles, UUID companyId, boolean unassignedHubOnly) {
    public UserListCriteria {
        allowedRoles = allowedRoles == null ? null : List.copyOf(allowedRoles);
    }
}
