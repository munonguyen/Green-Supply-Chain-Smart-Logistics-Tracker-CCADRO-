package com.ccadro.identity.entity;

import java.util.Set;

/** Business groups are used for account administration. Grants belong to an individual profile. */
public enum BusinessRole {
    ADMIN("ADMIN"),
    OPERATOR("OPERATOR", "DISPATCHER", "SAFETY_MANAGER", "ESG_AUDITOR", "HUB_MANAGER", "HUB_AUDITOR", "SHIPPER"),
    REVIEWER("REVIEWER"),
    DRIVER("DRIVER", "HUB_SHIPPER"),
    CUSTOMER("CUSTOMER");

    private final Set<String> profiles;

    BusinessRole(String... profiles) {
        this.profiles = Set.of(profiles);
    }

    public Set<String> profiles() {
        return profiles;
    }

    /** New central accounts use one of these five roles. Legacy profiles keep their old grants. */
    public static boolean isCoreProfile(String profile) {
        if (profile == null) return false;
        for (BusinessRole role : values()) {
            if (role.name().equals(profile)) return true;
        }
        return false;
    }

    public static BusinessRole forProfile(String profile) {
        if (profile == null) return null;
        for (BusinessRole role : values()) {
            if (role.profiles.contains(profile)) return role;
        }
        return null;
    }

    public static String scopedProfile(String profile, String hub, String shipper) {
        if (hub == null || hub.isBlank()) return profile;
        if ("DRIVER".equals(profile)) return "HUB_SHIPPER";
        if ("OPERATOR".equals(profile)) return shipper == null || shipper.isBlank() ? "HUB_MANAGER" : "HUB_SHIPPER";
        return profile;
    }
}
