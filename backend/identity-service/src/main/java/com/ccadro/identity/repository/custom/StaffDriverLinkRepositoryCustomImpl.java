package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class StaffDriverLinkRepositoryCustomImpl implements StaffDriverLinkRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<String> lockUsers(String account) {
        return jdbc.query(
                """
                SELECT u.username FROM users u JOIN user_roles ur ON ur.user_id = u.id
                 WHERE lower(u.username) = lower(?) AND NOT u.is_deleted AND u.status = 'ACTIVE'
                   AND ur.role_name = 'DRIVER' FOR UPDATE OF u
                """,
                (row, index) -> row.getString(1),
                account);
    }

    @Override
    public Boolean existsStaffProfiles(UUID id, String username) {
        return jdbc.queryForObject(
                """
                SELECT EXISTS (SELECT 1 FROM staff_profiles
                   WHERE id <> ? AND lower(username) = lower(?) AND NOT is_deleted
                     AND status = 'ACTIVE' AND role_code = 'DRIVER')
                """,
                Boolean.class,
                id,
                username);
    }

    @Override
    public List<String> findDriver(String username) {
        return jdbc.query(
                """
                SELECT driver_code FROM driver WHERE lower(account_username) = lower(?) AND NOT is_deleted
                """,
                (row, index) -> row.getString(1),
                username);
    }

    @Override
    public int insertDriver(String employeeCode, String fullName, String username) {
        return jdbc.update(
                """
                INSERT INTO driver (driver_code, full_name, account_username, status)
                VALUES (?, ?, ?, 'AVAILABLE')
                ON DUPLICATE KEY UPDATE account_username=IF(account_username IS NULL AND NOT is_deleted,VALUES(account_username),account_username)
                """,
                employeeCode,
                fullName,
                username);
    }

    @Override
    public int updateDriver(
            String fullName,
            String licenseClass,
            String licenseNumber,
            String licenseIssueDate,
            String licenseExpiryDate,
            String dateOfBirth,
            String username) {
        return jdbc.update(
                """
                UPDATE driver SET full_name = ?, license_class = ?, license_number = ?,
                    license_issue_date = ?, license_expiry_date = ?, date_of_birth = ?,
                    verified = true, updated_at = now()
                WHERE lower(account_username) = lower(?) AND NOT is_deleted
                """,
                fullName,
                licenseClass,
                licenseNumber,
                licenseIssueDate,
                licenseExpiryDate,
                dateOfBirth,
                username);
    }
}
