package com.ccadro.identity.repository.criteria;

import java.util.UUID;

public record StaffListCriteria(
        String roleCode,
        String roleCodes,
        String staffCategory,
        String verificationStatus,
        UUID branchId,
        String status) {}
