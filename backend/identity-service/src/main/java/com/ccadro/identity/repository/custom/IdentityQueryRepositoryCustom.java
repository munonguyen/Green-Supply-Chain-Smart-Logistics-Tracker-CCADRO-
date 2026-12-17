package com.ccadro.identity.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.identity.entity.Branch;
import com.ccadro.identity.entity.Company;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.entity.HubIamAccount;
import com.ccadro.identity.entity.JobApplication;
import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.entity.User;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface IdentityQueryRepositoryCustom {
    Map<UUID, Long> countUsersByCompany(List<UUID> ids);

    Map<UUID, Long> countStaffByBranch(List<UUID> ids);

    Map<UUID, String> findBranchNames(List<UUID> ids);

    PageResult<Map<String, Object>> applications(PageInput input, String status);

    Map<String, Object> companySummary();

    Map<String, Object> userSummary();

    Map<String, Object> branchSummary();

    Map<String, Object> staffSummary(String roleCodes);

    PageResult<User> findUsers(PageInput input, Map<String, Object> parameters);

    PageResult<Company> findCompanies(PageInput input, Map<String, Object> parameters);

    PageResult<Branch> findBranches(PageInput input, Map<String, Object> parameters);

    PageResult<StaffProfile> findStaff(PageInput input, Map<String, Object> parameters);

    PageResult<JobApplication> findRecruitment(PageInput input, Map<String, Object> parameters);

    PageResult<HubIamAccount> findHubAccounts(PageInput input, Map<String, Object> parameters);

    PageResult<HubAuthAuditLog> findHubLogs(PageInput input, Map<String, Object> parameters);
}
