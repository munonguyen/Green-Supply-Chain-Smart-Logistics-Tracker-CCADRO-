package com.ccadro.identity.security;

/** Method policies retain existing legacy role aliases during the five-role migration. */
public final class IdentityAccess {
    private IdentityAccess() {}

    public static final String ADMIN = "hasRole('ADMIN')";
    public static final String AUTHENTICATED = "isAuthenticated()";
    public static final String DIRECTORY = "hasAnyRole('ADMIN','OPERATOR','DISPATCHER','SAFETY_MANAGER')";
    public static final String AUDIT_DIRECTORY =
            "hasAnyRole('ADMIN','OPERATOR','DISPATCHER','SAFETY_MANAGER','ESG_AUDITOR')";
    public static final String BRANCH_READ =
            "hasAnyRole('ADMIN','REVIEWER','OPERATOR','DISPATCHER','SAFETY_MANAGER','ESG_AUDITOR')";
    public static final String COMPLIANCE = "hasAnyRole('ADMIN','OPERATOR','SAFETY_MANAGER')";
    public static final String RECRUITMENT = "hasAnyRole('ADMIN','REVIEWER','OPERATOR','SAFETY_MANAGER','HUB_MANAGER')";
    public static final String RECRUITMENT_APPROVE = "hasAnyRole('ADMIN','REVIEWER','OPERATOR','HUB_MANAGER')";
    public static final String OPERATIONS = "hasAnyRole('ADMIN','OPERATOR','DISPATCHER')";
    public static final String COMPANY_SELF_READ =
            "hasAnyRole('ADMIN','CUSTOMER','OPERATOR','DISPATCHER','SAFETY_MANAGER')";
    public static final String COMPANY_SELF_WRITE = "hasAnyRole('ADMIN','CUSTOMER')";
    public static final String HUB_READ = "hasAnyRole('ADMIN','OPERATOR','HUB_MANAGER','HUB_AUDITOR')";
    public static final String HUB_PAGE_READ = "hasAnyRole('ADMIN','HUB_MANAGER','HUB_AUDITOR')";
    public static final String HUB_WRITE =
            "hasAnyRole('ADMIN','OPERATOR','HUB_MANAGER') or hasAuthority('HUB_ACCOUNT_MANAGE')";
}
