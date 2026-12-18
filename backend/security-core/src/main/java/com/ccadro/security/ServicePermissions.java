package com.ccadro.security;

/** Coarse endpoint roles, preserving existing Gateway aliases; data ownership remains a domain rule. */
public final class ServicePermissions {
    private ServicePermissions() {}

    public static final String INTERNAL = "hasAuthority('INTERNAL_SERVICE')";
    public static final String PUBLIC = "permitAll()";
    public static final String ADMIN = "hasAnyRole('ADMIN')";
    public static final String CUSTOMER_ONLY = "hasRole('CUSTOMER')";
    public static final String CUSTOMER = "hasAnyRole('ADMIN','CUSTOMER')";
    public static final String MESSAGING = "hasAnyRole('ADMIN','CUSTOMER','DRIVER','OPERATOR','DISPATCHER')";
    public static final String CARBON_READ =
            "hasAnyRole('ADMIN','CUSTOMER','DRIVER','OPERATOR','DISPATCHER','ESG_AUDITOR')";
    public static final String CHAT =
            "hasAnyRole('ADMIN','CUSTOMER','DRIVER','OPERATOR','DISPATCHER','HUB_MANAGER','HUB_SHIPPER','SHIPPER')";
    public static final String FLEET_CUSTOMER_READ =
            "hasAnyRole('ADMIN','CUSTOMER','DRIVER','OPERATOR','DISPATCHER','SAFETY_MANAGER','ESG_AUDITOR')";
    public static final String CUSTOMER_OPERATIONS = "hasAnyRole('ADMIN','CUSTOMER','OPERATOR','DISPATCHER')";
    public static final String DRIVER = "hasAnyRole('ADMIN','DRIVER')";
    public static final String HUB_DELIVERY_READ =
            "hasAnyRole('ADMIN','DRIVER','HUB_MANAGER','HUB_SHIPPER','HUB_AUDITOR','SHIPPER')";
    public static final String HUB_DELIVERY = "hasAnyRole('ADMIN','DRIVER','HUB_MANAGER','HUB_SHIPPER','SHIPPER')";
    public static final String DRIVER_OPERATIONS = "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER')";
    public static final String TRANSPORT_READ = "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','ESG_AUDITOR')";
    public static final String HUB_READ =
            "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','HUB_MANAGER','HUB_SHIPPER','HUB_AUDITOR','SHIPPER')";
    public static final String HUB_WORK =
            "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','HUB_MANAGER','HUB_SHIPPER','SHIPPER')";
    public static final String FLEET_READ = "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','SAFETY_MANAGER')";
    public static final String TRACKING_READ =
            "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','SAFETY_MANAGER','ESG_AUDITOR')";
    public static final String HUB_CATALOGUE =
            "hasAnyRole('ADMIN','DRIVER','OPERATOR','DISPATCHER','SAFETY_MANAGER','HUB_MANAGER','HUB_SHIPPER','HUB_AUDITOR','SHIPPER')";
    public static final String DRIVER_SAFETY = "hasAnyRole('ADMIN','DRIVER','OPERATOR','SAFETY_MANAGER')";
    public static final String OPERATIONS = "hasAnyRole('ADMIN','OPERATOR','DISPATCHER')";
    public static final String HUB_OPERATIONS = "hasAnyRole('ADMIN','OPERATOR','DISPATCHER','HUB_MANAGER')";
    public static final String FLEET_OPERATIONS = "hasAnyRole('ADMIN','OPERATOR','DISPATCHER','SAFETY_MANAGER')";
    public static final String FLEET_AUDIT =
            "hasAnyRole('ADMIN','OPERATOR','DISPATCHER','SAFETY_MANAGER','ESG_AUDITOR')";
    public static final String CARBON_AUDIT = "hasAnyRole('ADMIN','OPERATOR','ESG_AUDITOR')";
    public static final String SAFETY = "hasAnyRole('ADMIN','OPERATOR','SAFETY_MANAGER')";
    public static final String REVIEWER = "hasAnyRole('ADMIN','REVIEWER')";
}
