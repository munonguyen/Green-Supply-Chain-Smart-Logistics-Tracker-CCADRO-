package com.ccadro.identity.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.*;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.identity.dto.response.*;
import com.ccadro.identity.entity.*;
import com.ccadro.identity.mapper.*;
import com.ccadro.identity.security.HubScopePolicy;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.pagination.*;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class IdentityListQueryService {
    private final EntityManager em;
    private final JdbcTemplate jdbc;
    private final HubIamAccountMapper hubAccounts;
    private final JobApplicationMapper applications;
    private final UserMapper users;
    private final CompanyMapper companies;
    private final BranchMapper branches;
    private final StaffProfileMapper staff;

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
                            result.put(com.ccadro.database.SqlValues.uuid(rs.getObject("owner")), rs.getLong("n"));
                        });
        return result;
    }

    public PageResult<?> users(
            PageInput input, String status, String role, String accountType, UUID companyId, IdentityPrincipal caller) {
        Object roleNames = role;
        if ("CUSTOMER".equals(accountType)) roleNames = Set.of("CUSTOMER");
        else if ("INTERNAL".equals(accountType))
            roleNames = Arrays.stream(BusinessRole.values())
                    .filter(r -> r != BusinessRole.CUSTOMER)
                    .flatMap(r -> r.profiles().stream())
                    .filter(r -> !r.startsWith("HUB_") && !r.equals("SHIPPER"))
                    .toList();
        boolean admin = caller.isAdmin();
        if (!admin) {
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        var page = JpaPages.query(
                        em,
                        User.class,
                        input,
                        filters(
                                "status",
                                status,
                                "roles.name",
                                roleNames,
                                "companyId",
                                companyId,
                                "assignedHubCode",
                                "INTERNAL".equals(accountType) ? JpaPages.TextPresence.EMPTY : null))
                .map(users::toResponse);
        return (admin ? page : page.map(UserDirectoryEntry::from));
    }

    public PageResult<CompanyResponse> companies(PageInput input, String kycStatus) {
        var page = JpaPages.query(em, Company.class, input, filters("kycStatus", kycStatus));
        var counts = counts(
                "users",
                "company_id",
                page.content().stream().map(Company::getId).toList());
        return (page.map(c -> companies.toResponse(c, counts.getOrDefault(c.getId(), 0L))));
    }

    public PageResult<BranchResponse> branches(PageInput input, String region, String status) {
        var page = JpaPages.query(em, Branch.class, input, filters("region", region, "status", status));
        var counts = counts(
                "staff_profiles",
                "branch_id",
                page.content().stream().map(Branch::getId).toList());
        return (page.map(b -> branches.toResponse(b, counts.getOrDefault(b.getId(), 0L))));
    }

    public PageResult<StaffProfileResponse> staff(
            PageInput input,
            String roleCode,
            String roleCodes,
            String staffCategory,
            String verificationStatus,
            UUID branchId,
            String status) {
        var page = JpaPages.query(
                em,
                StaffProfile.class,
                input,
                filters(
                        "roleCode",
                        roleCode != null ? roleCode : (roleCodes == null ? null : Arrays.asList(roleCodes.split(","))),
                        "staffCategory",
                        staffCategory,
                        "verificationStatus",
                        verificationStatus,
                        "branchId",
                        branchId,
                        "status",
                        status));
        var ids = page.content().stream()
                .map(StaffProfile::getBranchId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> names = new HashMap<>();
        if (!ids.isEmpty())
            new NamedParameterJdbcTemplate(jdbc)
                    .query("SELECT id,branch_name FROM branches WHERE id IN (:ids)", Map.of("ids", ids), rs -> {
                        names.put(com.ccadro.database.SqlValues.uuid(rs.getObject("id")), rs.getString("branch_name"));
                    });
        return (page.map(s -> staff.toResponse(s, names.get(s.getBranchId()))));
    }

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

    public PageResult<JobApplicationResponse> recruitment(
            PageInput input, String status, String roleCode, UUID branchId) {
        var page = JpaPages.query(
                em,
                JobApplication.class,
                input,
                filters("applicationStatus", status, "appliedRoleCode", roleCode, "preferredBranchId", branchId),
                "createdAt",
                false);
        var ids = page.content().stream()
                .map(JobApplication::getPreferredBranchId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> names = new HashMap<>();
        if (!ids.isEmpty())
            new NamedParameterJdbcTemplate(jdbc)
                    .query("SELECT id,branch_name FROM branches WHERE id IN (:ids)", Map.of("ids", ids), rs -> {
                        names.put(com.ccadro.database.SqlValues.uuid(rs.getObject("id")), rs.getString("branch_name"));
                    });
        return (page.map(a -> applications.toResponse(a, names.get(a.getPreferredBranchId()))));
    }

    public PageResult<com.ccadro.identity.dto.response.HubIamAccountResponse> hubAccounts(
            PageInput input, String hubCode, IdentityPrincipal caller) {
        return (JpaPages.query(
                        em,
                        HubIamAccount.class,
                        input,
                        filters("assignedHubCode", HubScopePolicy.resolve(hubCode, caller)))
                .map(hubAccounts::toResponse));
    }

    public PageResult<HubAuthAuditLog> hubLogs(PageInput input, String hubCode, IdentityPrincipal caller) {
        return (JpaPages.query(
                em,
                HubAuthAuditLog.class,
                input,
                filters("hubCode", HubScopePolicy.resolve(hubCode, caller)),
                "createdAt",
                false));
    }
}
