package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface StaffDriverLinkRepositoryCustom {
    List<String> lockUsers(String account);

    Boolean existsStaffProfiles(UUID id, String username);

    List<String> findDriver(String username);

    int insertDriver(String employeeCode, String fullName, String username);

    int updateDriver(
            String fullName,
            String licenseClass,
            String licenseNumber,
            String licenseIssueDate,
            String licenseExpiryDate,
            String dateOfBirth,
            String username);
}
