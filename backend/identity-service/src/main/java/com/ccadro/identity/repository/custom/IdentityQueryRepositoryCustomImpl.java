package com.ccadro.identity.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.database.utils.SqlValues;
import com.ccadro.identity.entity.Branch;
import com.ccadro.identity.entity.Company;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.entity.HubIamAccount;
import com.ccadro.identity.entity.JobApplication;
import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.repository.criteria.StaffListCriteria;
import com.ccadro.identity.repository.criteria.UserListCriteria;
import com.ccadro.pagination.JdbcPages;
import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class IdentityQueryRepositoryCustomImpl implements IdentityQueryRepositoryCustom {
    private final JdbcTemplate jdbc;
    private final EntityManager em;

    private Map<UUID, Long> counts(String table, String relation, List<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        var result = new HashMap<UUID, Long>();
        new NamedParameterJdbcTemplate(jdbc)
                .query(
                        "SELECT "
                                + relation
                                + " AS owner,count(*) AS n FROM "
                                + table
                                + " WHERE is_deleted=false AND "
                                + relation
                                + " IN (:ids) GROUP BY "
                                + relation,
                        Map.of("ids", ids),
                        rs -> {
                            result.put(SqlValues.uuid(rs.getObject("owner")), rs.getLong("n"));
                        });
        return result;
    }

    @Override
    public PageResult<Map<String, Object>> applications(PageInput input, String status) {
        String sql =
                """
            SELECT id, applicant_username, status, CAST(profile_json AS CHAR) AS profile_json, submitted_at
            FROM company_applications
            WHERE (:status = ''
                   OR status = :status)
              AND (:q = ''
                   OR UNACCENT_IMMUTABLE(LOWER(CONCAT(CAST(profile_json AS CHAR), ' ', applicant_username))) LIKE :qLike ESCAPE '!')
            """;
        String q = JpaPages.normalize(Objects.toString(input.getQ(), "").strip());
        return (JdbcPages.query(
                jdbc,
                sql,
                "submitted_at DESC,id DESC",
                Map.of("status", Objects.toString(status, ""), "q", q, "qLike", "%" + JpaPages.escape(q) + "%"),
                input));
    }

    @Override
    public Map<String, Object> companySummary() {
        return (jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN NOT is_deleted THEN 1
                         END) AS active, COUNT(CASE WHEN is_deleted THEN 1
                                               END) AS deleted,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND kyc_status = 'VERIFIED' THEN 1
                         END) AS verified, COALESCE(SUM(CASE WHEN NOT is_deleted THEN credit_limit_vnd
                                                        END), 0) AS credit
            FROM companies
            """));
    }

    @Override
    public Map<String, Object> userSummary() {
        return (jdbc.queryForMap(
                """
            SELECT COUNT(DISTINCT CASE WHEN NOT u.is_deleted THEN u.id
                                  END) AS active, COUNT(DISTINCT CASE WHEN u.is_deleted THEN u.id
                                                                 END) AS deleted,
                   COUNT(DISTINCT CASE
                                      WHEN NOT u.is_deleted
                                           AND u.status = 'ACTIVE'
                                           AND (u.locked_until IS NULL
                                                OR u.locked_until < CURRENT_TIMESTAMP()) THEN u.id
                                  END) AS enabled,
                   COUNT(DISTINCT CASE
                                      WHEN NOT u.is_deleted
                                           AND (u.status <> 'ACTIVE'
                                                OR u.locked_until > CURRENT_TIMESTAMP()) THEN u.id
                                  END) AS locked, COUNT(DISTINCT CASE
                                                                     WHEN NOT u.is_deleted
                                                                          AND ur.role_name = 'CUSTOMER' THEN u.id
                                                                 END) AS customer,
                   COUNT(DISTINCT CASE
                                      WHEN NOT u.is_deleted
                                           AND (ur.role_name IN ('HUB_MANAGER',
                                                             'HUB_SHIPPER', 'HUB_AUDITOR', 'SHIPPER')
                                                OR (ur.role_name IN ('OPERATOR',
                                                                 'DRIVER')
                                                    AND COALESCE(u.assigned_hub_code, '') <> '')) THEN u.id
                                  END) AS shipper,
                   COUNT(DISTINCT CASE
                                      WHEN NOT u.is_deleted
                                           AND NOT ur.role_name IN ('CUSTOMER',
                                                                'HUB_MANAGER', 'HUB_SHIPPER', 'HUB_AUDITOR', 'SHIPPER')
                                           AND COALESCE(u.assigned_hub_code, '') = '' THEN u.id
                                  END) AS internal
            FROM users AS u
            LEFT JOIN user_roles AS ur ON ur.user_id = u.id
            """));
    }

    @Override
    public Map<String, Object> branchSummary() {
        var data = jdbc.queryForMap(
                """
            SELECT COUNT(CASE WHEN NOT is_deleted THEN 1
                         END) AS active, COUNT(CASE WHEN is_deleted THEN 1
                                               END) AS deleted,
                   COALESCE(SUM(CASE WHEN NOT is_deleted THEN monthly_revenue_target_vnd
                                END), 0) AS revenue_target, COALESCE(SUM(CASE WHEN NOT is_deleted THEN vehicle_capacity
                                                                         END),
                                                              0) AS vehicle_capacity
            FROM branches
            """);
        data.put(
                "staff",
                jdbc.queryForObject(
                        "SELECT count(*) FROM staff_profiles WHERE NOT is_deleted AND status='ACTIVE'", Long.class));
        return (data);
    }

    @Override
    public Map<String, Object> staffSummary(String roleCodes) {
        String where = roleCodes == null || roleCodes.isBlank() ? "" : " WHERE role_code IN (:roles)";
        Map<String, Object> values = where.isEmpty() ? Map.of() : Map.of("roles", Arrays.asList(roleCodes.split(",")));
        var named = new NamedParameterJdbcTemplate(jdbc);
        var data = named.queryForMap(
                """
            SELECT COUNT(CASE WHEN NOT is_deleted THEN 1
                         END) AS active, COUNT(CASE WHEN is_deleted THEN 1
                                               END) AS deleted,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND verification_status = 'APPROVED' THEN 1
                         END) AS approved,
                   COUNT(CASE
                             WHEN NOT is_deleted
                                  AND verification_status IN ('PENDING_REVIEW',
                                                          'REVISION_REQUIRED') THEN 1
                         END) AS pending, COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd
                                                       END), 0) AS salary
            FROM staff_profiles
            """
                        + where,
                values);
        data.put(
                "roles",
                named.queryForList(
                        """
            SELECT role_code, COUNT(CASE WHEN NOT is_deleted THEN 1
                                    END) AS COUNT,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status = 'ACTIVE' THEN 1
                         END) AS active_count, COUNT(CASE WHEN NOT is_deleted
                                                              AND status = 'ON_LEAVE' THEN 1
                                                     END) AS leave_count,
                   COUNT(CASE WHEN NOT is_deleted
                                  AND status = 'SUSPENDED' THEN 1
                         END) AS suspended_count, COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd
                                                               END), 0) AS payroll
            FROM staff_profiles
            """
                                + where
                                + " GROUP BY role_code",
                        values));
        return (data);
    }

    @Override
    public PageResult<User> findUsers(PageInput input, UserListCriteria criteria) {
        return JpaPages.query(
                em,
                User.class,
                input,
                filters(
                        "status",
                        criteria.status(),
                        "roles.name",
                        criteria.allowedRoles() == null ? criteria.role() : criteria.allowedRoles(),
                        "companyId",
                        criteria.companyId(),
                        "assignedHubCode",
                        criteria.unassignedHubOnly() ? JpaPages.TextPresence.EMPTY : null));
    }

    @Override
    public PageResult<Company> findCompanies(PageInput input, String kycStatus) {
        return JpaPages.query(em, Company.class, input, filters("kycStatus", kycStatus));
    }

    @Override
    public PageResult<Branch> findBranches(PageInput input, String region, String status) {
        return JpaPages.query(em, Branch.class, input, filters("region", region, "status", status));
    }

    @Override
    public PageResult<StaffProfile> findStaff(PageInput input, StaffListCriteria criteria) {
        return JpaPages.query(
                em,
                StaffProfile.class,
                input,
                filters(
                        "roleCode",
                        criteria.roleCode() != null
                                ? criteria.roleCode()
                                : (criteria.roleCodes() == null
                                        ? null
                                        : Arrays.asList(criteria.roleCodes().split(","))),
                        "staffCategory",
                        criteria.staffCategory(),
                        "verificationStatus",
                        criteria.verificationStatus(),
                        "branchId",
                        criteria.branchId(),
                        "status",
                        criteria.status()));
    }

    @Override
    public PageResult<JobApplication> findRecruitment(PageInput input, String status, String roleCode, UUID branchId) {
        return JpaPages.query(
                em,
                JobApplication.class,
                input,
                filters("applicationStatus", status, "appliedRoleCode", roleCode, "preferredBranchId", branchId),
                "createdAt",
                false);
    }

    @Override
    public PageResult<HubIamAccount> findHubAccounts(PageInput input, String hubCode) {
        return JpaPages.query(em, HubIamAccount.class, input, filters("assignedHubCode", hubCode));
    }

    @Override
    public PageResult<HubAuthAuditLog> findHubLogs(PageInput input, String hubCode) {
        return JpaPages.query(em, HubAuthAuditLog.class, input, filters("hubCode", hubCode), "createdAt", false);
    }

    @Override
    public Map<UUID, Long> countUsersByCompany(List<UUID> ids) {
        return counts("users", "company_id", ids);
    }

    @Override
    public Map<UUID, Long> countStaffByBranch(List<UUID> ids) {
        return counts("staff_profiles", "branch_id", ids);
    }

    @Override
    public Map<UUID, String> findBranchNames(List<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<UUID, String> names = new HashMap<>();
        new NamedParameterJdbcTemplate(jdbc)
                .query("SELECT id,branch_name FROM branches WHERE id IN (:ids)", Map.of("ids", ids), rs -> {
                    names.put(
                            com.ccadro.database.utils.SqlValues.uuid(rs.getObject("id")), rs.getString("branch_name"));
                });
        return names;
    }
}
