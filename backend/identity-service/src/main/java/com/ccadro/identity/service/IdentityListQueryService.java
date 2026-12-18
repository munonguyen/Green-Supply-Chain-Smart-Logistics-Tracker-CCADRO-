package com.ccadro.identity.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.identity.dto.response.BranchResponse;
import com.ccadro.identity.dto.response.CompanyResponse;
import com.ccadro.identity.dto.response.HubIamAccountResponse;
import com.ccadro.identity.dto.response.JobApplicationResponse;
import com.ccadro.identity.dto.response.StaffProfileResponse;
import com.ccadro.identity.dto.response.UserDirectoryEntry;
import com.ccadro.identity.entity.Branch;
import com.ccadro.identity.entity.BusinessRole;
import com.ccadro.identity.entity.Company;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.entity.JobApplication;
import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.mapper.BranchMapper;
import com.ccadro.identity.mapper.CompanyMapper;
import com.ccadro.identity.mapper.HubIamAccountMapper;
import com.ccadro.identity.mapper.JobApplicationMapper;
import com.ccadro.identity.mapper.StaffProfileMapper;
import com.ccadro.identity.mapper.UserMapper;
import com.ccadro.identity.repository.criteria.StaffListCriteria;
import com.ccadro.identity.repository.criteria.UserListCriteria;
import com.ccadro.identity.repository.custom.IdentityQueryRepositoryCustom;
import com.ccadro.identity.security.HubScopePolicy;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class IdentityListQueryService {
    private final IdentityQueryRepositoryCustom queries;

    private final HubIamAccountMapper hubAccounts;
    private final JobApplicationMapper applications;
    private final UserMapper users;
    private final CompanyMapper companies;
    private final BranchMapper branches;
    private final StaffProfileMapper staff;

    public PageResult<?> users(
            PageInput input, String status, String role, String accountType, UUID companyId, IdentityPrincipal caller) {
        List<String> roleNames = null;
        if ("CUSTOMER".equals(accountType)) roleNames = List.of("CUSTOMER");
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
        var page = queries.findUsers(
                        input, new UserListCriteria(status, role, roleNames, companyId, "INTERNAL".equals(accountType)))
                .map(users::toResponse);
        return (admin ? page : page.map(UserDirectoryEntry::from));
    }

    public PageResult<CompanyResponse> companies(PageInput input, String kycStatus) {
        var page = queries.findCompanies(input, kycStatus);
        var counts = queries.countUsersByCompany(
                page.content().stream().map(Company::getId).toList());
        return (page.map(c -> companies.toResponse(c, counts.getOrDefault(c.getId(), 0L))));
    }

    public PageResult<BranchResponse> branches(PageInput input, String region, String status) {
        var page = queries.findBranches(input, region, status);
        var counts = queries.countStaffByBranch(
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
        var page = queries.findStaff(
                input, new StaffListCriteria(roleCode, roleCodes, staffCategory, verificationStatus, branchId, status));
        var ids = page.content().stream()
                .map(StaffProfile::getBranchId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> names = queries.findBranchNames(ids);
        return (page.map(s -> staff.toResponse(s, s.getBranchId() == null ? null : names.get(s.getBranchId()))));
    }

    public PageResult<Map<String, Object>> applications(PageInput input, String status) {
        return queries.applications(input, status);
    }

    public Map<String, Object> companySummary() {
        return queries.companySummary();
    }

    public Map<String, Object> userSummary() {
        return queries.userSummary();
    }

    public Map<String, Object> branchSummary() {
        return queries.branchSummary();
    }

    public Map<String, Object> staffSummary(String roleCodes) {
        return queries.staffSummary(roleCodes);
    }

    public PageResult<JobApplicationResponse> recruitment(
            PageInput input, String status, String roleCode, UUID branchId) {
        var page = queries.findRecruitment(input, status, roleCode, branchId);
        var ids = page.content().stream()
                .map(JobApplication::getPreferredBranchId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> names = queries.findBranchNames(ids);
        return (page.map(a -> applications.toResponse(
                a, a.getPreferredBranchId() == null ? null : names.get(a.getPreferredBranchId()))));
    }

    public PageResult<HubIamAccountResponse> hubAccounts(PageInput input, String hubCode, IdentityPrincipal caller) {
        return (queries.findHubAccounts(input, HubScopePolicy.resolve(hubCode, caller))
                .map(hubAccounts::toResponse));
    }

    public PageResult<HubAuthAuditLog> hubLogs(PageInput input, String hubCode, IdentityPrincipal caller) {
        return (queries.findHubLogs(input, HubScopePolicy.resolve(hubCode, caller)));
    }
}
