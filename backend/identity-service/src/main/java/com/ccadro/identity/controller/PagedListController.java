package com.ccadro.identity.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.identity.dto.response.*;
import com.ccadro.identity.entity.*;
import com.ccadro.identity.mapper.*;
import com.ccadro.identity.util.CallerAuthUtils;
import com.ccadro.pagination.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;
  private final JdbcTemplate jdbc;
  private final HubIamAccountMapper hubAccounts;
  private final JobApplicationMapper applications;
  private final UserMapper users;
  private final CompanyMapper companies;
  private final BranchMapper branches;
  private final StaffProfileMapper staff;

  private void read(String scope, boolean audit) {
    if (audit)
      CallerAuthUtils.requireAnyRole(
          scope,
          "Không đủ quyền xem danh sách",
          "ROLE_ADMIN",
          "ROLE_OPERATOR",
          "ROLE_DISPATCHER",
          "ROLE_SAFETY_MANAGER",
          "ROLE_ESG_AUDITOR");
    else
      CallerAuthUtils.requireAnyRole(
          scope,
          "Không đủ quyền xem danh sách",
          "ROLE_ADMIN",
          "ROLE_OPERATOR",
          "ROLE_DISPATCHER",
          "ROLE_SAFETY_MANAGER");
  }

  private Map<UUID, Long> counts(String table, String relation, List<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    String sql;
    if ("users".equals(table) && "company_id".equals(relation)) {
      sql = "SELECT company_id AS owner,count(*) AS n FROM users WHERE is_deleted=false AND company_id IN (:ids) GROUP BY company_id";
    } else if ("staff_profiles".equals(table) && "branch_id".equals(relation)) {
      sql = "SELECT branch_id AS owner,count(*) AS n FROM staff_profiles WHERE is_deleted=false AND branch_id IN (:ids) GROUP BY branch_id";
    } else {
      throw new IllegalArgumentException("Unsupported count target: " + table + "." + relation);
    }
    var result = new HashMap<UUID, Long>();
    new NamedParameterJdbcTemplate(jdbc)
        .query(
            sql,
            Map.of("ids", ids),
            rs -> {
              result.put(com.ccadro.database.SqlValues.uuid(rs.getObject("owner")), rs.getLong("n"));
            });
    return result;
  }

  @GetMapping("/users/page")
  public PageEnvelope<PageResult<UserResponse>> users(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String role,
      @RequestParam(required = false) String accountType,
      @RequestParam(required = false) UUID companyId,
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, false);
    Object roleNames = role;
    if ("CUSTOMER".equals(accountType)) roleNames = Set.of("CUSTOMER");
    else if ("INTERNAL".equals(accountType))
      roleNames =
          Arrays.stream(BusinessRole.values())
              .filter(r -> r != BusinessRole.CUSTOMER)
              .flatMap(r -> r.profiles().stream())
              .filter(r -> !r.startsWith("HUB_") && !r.equals("SHIPPER"))
              .toList();
    return PageEnvelope.of(
        JpaPages.query(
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
            .map(users::toResponse));
  }

  @GetMapping("/companies/page")
  public PageEnvelope<PageResult<CompanyResponse>> companies(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String kycStatus,
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, false);
    var page = JpaPages.query(em, Company.class, input, filters("kycStatus", kycStatus));
    var counts =
        counts("users", "company_id", page.content().stream().map(Company::getId).toList());
    return PageEnvelope.of(
        page.map(c -> companies.toResponse(c, counts.getOrDefault(c.getId(), 0L))));
  }

  @GetMapping("/branches/page")
  public PageEnvelope<PageResult<BranchResponse>> branches(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String region,
      @RequestParam(required = false) String status,
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, true);
    var page = JpaPages.query(em, Branch.class, input, filters("region", region, "status", status));
    var counts =
        counts("staff_profiles", "branch_id", page.content().stream().map(Branch::getId).toList());
    return PageEnvelope.of(
        page.map(b -> branches.toResponse(b, counts.getOrDefault(b.getId(), 0L))));
  }

  @GetMapping("/staff/page")
  public PageEnvelope<PageResult<StaffProfileResponse>> staff(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String roleCode,
      @RequestParam(required = false) String roleCodes,
      @RequestParam(required = false) String staffCategory,
      @RequestParam(required = false) String verificationStatus,
      @RequestParam(required = false) UUID branchId,
      @RequestParam(required = false) String status,
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, true);
    var page =
        JpaPages.query(
            em,
            StaffProfile.class,
            input,
            filters(
                "roleCode",
                roleCode != null
                    ? roleCode
                    : (roleCodes == null ? null : Arrays.asList(roleCodes.split(","))),
                "staffCategory",
                staffCategory,
                "verificationStatus",
                verificationStatus,
                "branchId",
                branchId,
                "status",
                status));
    var ids =
        page.content().stream()
            .map(StaffProfile::getBranchId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    Map<UUID, String> names = new HashMap<>();
    if (!ids.isEmpty())
      new NamedParameterJdbcTemplate(jdbc)
          .query(
              "SELECT id,branch_name FROM branches WHERE id IN (:ids)",
              Map.of("ids", ids),
              rs -> {
                names.put(com.ccadro.database.SqlValues.uuid(rs.getObject("id")), rs.getString("branch_name"));
              });
    return PageEnvelope.of(page.map(s -> staff.toResponse(s, names.get(s.getBranchId()))));
  }

  @GetMapping("/companies/onboarding/page")
  public PageEnvelope<PageResult<Map<String, Object>>> applications(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestHeader("X-Auth-Scope") String scope) {
    CallerAuthUtils.requireAdmin(scope, "Chỉ quản trị viên được xem hồ sơ doanh nghiệp");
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
    return PageEnvelope.of(
        JdbcPages.query(
            jdbc,
            sql,
            "submitted_at DESC,id DESC",
            Map.of(
                "status",
                Objects.toString(status, ""),
                "q",
                q,
                "qLike",
                "%" + JpaPages.escape(q) + "%"),
            input));
  }

  @GetMapping("/companies/summary")
  public PageEnvelope<Map<String, Object>> companySummary(
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, false);
    return PageEnvelope.of(
        jdbc.queryForMap(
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

  @GetMapping("/users/summary")
  public PageEnvelope<Map<String, Object>> userSummary(
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, false);
    return PageEnvelope.of(
        jdbc.queryForMap(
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

  @GetMapping("/branches/summary")
  public PageEnvelope<Map<String, Object>> branchSummary(
      @RequestHeader("X-Auth-Scope") String scope) {
    read(scope, true);
    var data =
        jdbc.queryForMap(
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
            "SELECT count(*) FROM staff_profiles WHERE NOT is_deleted AND status='ACTIVE'",
            Long.class));
    return PageEnvelope.of(data);
  }

  @GetMapping("/staff/summary")
  public PageEnvelope<Map<String, Object>> staffSummary(
      @RequestHeader("X-Auth-Scope") String scope,
      @RequestParam(required = false) String roleCodes) {
    read(scope, true);
    boolean hasRoles = roleCodes != null && !roleCodes.isBlank();
    Map<String, Object> values =
        hasRoles ? Map.of("roles", Arrays.asList(roleCodes.split(","))) : Map.of();
    var named = new NamedParameterJdbcTemplate(jdbc);
    var data =
        named.queryForMap(
            hasRoles
                ? """
                  SELECT COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active,
                         COUNT(CASE WHEN is_deleted THEN 1 END) AS deleted,
                         COUNT(CASE WHEN NOT is_deleted AND verification_status = 'APPROVED' THEN 1 END) AS approved,
                         COUNT(CASE WHEN NOT is_deleted AND verification_status IN ('PENDING_REVIEW', 'REVISION_REQUIRED') THEN 1 END) AS pending,
                         COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd END), 0) AS salary
                  FROM staff_profiles
                  WHERE role_code IN (:roles)
                  """
                : """
                  SELECT COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active,
                         COUNT(CASE WHEN is_deleted THEN 1 END) AS deleted,
                         COUNT(CASE WHEN NOT is_deleted AND verification_status = 'APPROVED' THEN 1 END) AS approved,
                         COUNT(CASE WHEN NOT is_deleted AND verification_status IN ('PENDING_REVIEW', 'REVISION_REQUIRED') THEN 1 END) AS pending,
                         COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd END), 0) AS salary
                  FROM staff_profiles
                  """,
            values);
    data.put(
        "roles",
        named.queryForList(
            hasRoles
                ? """
                  SELECT role_code,
                         COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS COUNT,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'ACTIVE' THEN 1 END) AS active_count,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'ON_LEAVE' THEN 1 END) AS leave_count,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'SUSPENDED' THEN 1 END) AS suspended_count,
                         COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd END), 0) AS payroll
                  FROM staff_profiles
                  WHERE role_code IN (:roles)
                  GROUP BY role_code
                  """
                : """
                  SELECT role_code,
                         COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS COUNT,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'ACTIVE' THEN 1 END) AS active_count,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'ON_LEAVE' THEN 1 END) AS leave_count,
                         COUNT(CASE WHEN NOT is_deleted AND status = 'SUSPENDED' THEN 1 END) AS suspended_count,
                         COALESCE(SUM(CASE WHEN NOT is_deleted THEN base_salary_vnd END), 0) AS payroll
                  FROM staff_profiles
                  GROUP BY role_code
                  """,
            values));
    return PageEnvelope.of(data);
  }

  @GetMapping("/applications/page")
  public PageEnvelope<PageResult<JobApplicationResponse>> recruitment(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String roleCode,
      @RequestParam(required = false) UUID branchId,
      @RequestHeader("X-Auth-Scope") String scope) {
    CallerAuthUtils.requireAnyRole(
        scope,
        "Không đủ quyền xem hồ sơ ứng tuyển",
        "ROLE_ADMIN",
        "ROLE_OPERATOR",
        "ROLE_SAFETY_MANAGER",
        "ROLE_HUB_MANAGER");
    var page =
        JpaPages.query(
            em,
            JobApplication.class,
            input,
            filters(
                "applicationStatus",
                status,
                "appliedRoleCode",
                roleCode,
                "preferredBranchId",
                branchId),
            "createdAt",
            false);
    var ids =
        page.content().stream()
            .map(JobApplication::getPreferredBranchId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    Map<UUID, String> names = new HashMap<>();
    if (!ids.isEmpty())
      new NamedParameterJdbcTemplate(jdbc)
          .query(
              "SELECT id,branch_name FROM branches WHERE id IN (:ids)",
              Map.of("ids", ids),
              rs -> {
                names.put(com.ccadro.database.SqlValues.uuid(rs.getObject("id")), rs.getString("branch_name"));
              });
    return PageEnvelope.of(
        page.map(a -> applications.toResponse(a, names.get(a.getPreferredBranchId()))));
  }

  private String hub(String requested, String scope, String assigned) {
    CallerAuthUtils.requireAnyRole(
        scope,
        "Không đủ quyền xem danh bạ Trụ sở",
        "ROLE_ADMIN",
        "ROLE_HUB_MANAGER",
        "ROLE_HUB_AUDITOR");
    boolean admin = Arrays.asList(scope.split("\\s+")).contains("ROLE_ADMIN");
    if (!admin
        && (assigned == null
            || assigned.isBlank()
            || (requested != null
                && !requested.isBlank()
                && !requested.equalsIgnoreCase(assigned))))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được truy cập Trụ sở khác");
    return admin
        ? (requested == null || requested.isBlank() || requested.equalsIgnoreCase("ALL")
            ? null
            : requested)
        : assigned;
  }

  @GetMapping("/auth/hub-accounts/page")
  public PageEnvelope<PageResult<com.ccadro.identity.dto.response.HubIamAccountResponse>>
      hubAccounts(
          @ModelAttribute PageInput input,
          @RequestParam(required = false) String hubCode,
          @RequestHeader("X-Auth-Scope") String scope,
          @RequestHeader(value = "X-Auth-Hub-Code", required = false) String assigned) {
    return PageEnvelope.of(
        JpaPages.query(
                em,
                HubIamAccount.class,
                input,
                filters("assignedHubCode", hub(hubCode, scope, assigned)))
            .map(hubAccounts::toResponse));
  }

  @GetMapping("/auth/hub-audit-logs/page")
  public PageEnvelope<PageResult<HubAuthAuditLog>> hubLogs(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String hubCode,
      @RequestHeader("X-Auth-Scope") String scope,
      @RequestHeader(value = "X-Auth-Hub-Code", required = false) String assigned) {
    return PageEnvelope.of(
        JpaPages.query(
            em,
            HubAuthAuditLog.class,
            input,
            filters("hubCode", hub(hubCode, scope, assigned)),
            "createdAt",
            false));
  }
}
