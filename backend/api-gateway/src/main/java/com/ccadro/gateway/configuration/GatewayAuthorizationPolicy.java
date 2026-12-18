package com.ccadro.gateway.configuration;

import java.util.Arrays;
import java.util.Set;

import org.springframework.http.HttpMethod;

/** Reactive edge policy; business services independently enforce their annotation and data rules. */
public final class GatewayAuthorizationPolicy {
    private GatewayAuthorizationPolicy() {}

    public static boolean isAuthorized(
            String apiPrefix, String path, HttpMethod method, String scope, String customerId) {
        if (scope != null && Arrays.asList(scope.split("\\s+")).contains("PASSWORD_CHANGE_REQUIRED")) {
            String verb = method != null ? method.name() : "GET";
            return verb.equals("GET") && path.equals(apiPrefix + "/users/me")
                    || verb.equals("POST")
                            && Set.of(
                                            apiPrefix + "/auth/change-password",
                                            apiPrefix + "/auth/logout",
                                            apiPrefix + "/auth/logout-all")
                                    .contains(path);
        }
        Set<String> roles = new java.util.HashSet<>();
        if (scope != null) {
            Arrays.stream(scope.split("\\s+"))
                    .filter(token -> token.startsWith("ROLE_"))
                    .map(token -> token.substring(5))
                    .forEach(roles::add);
        }
        if (roles.contains("ADMIN")) return true;
        String verb = method != null ? method.name() : "GET";

        if (path.startsWith(apiPrefix + "/admin/system/")) return roles.contains("ADMIN");

        boolean isOps = roles.contains("OPERATOR") || roles.contains("DISPATCHER");
        boolean isSafety = roles.contains("OPERATOR") || roles.contains("SAFETY_MANAGER");
        boolean isAuditor = roles.contains("OPERATOR") || roles.contains("ESG_AUDITOR");
        boolean isHubMgr = roles.contains("HUB_MANAGER");
        if (path.equals(apiPrefix + "/operations/dashboard")) return verb.equals("GET") && isOps;

        if (!verb.equals("GET")
                && !path.equals(apiPrefix + "/users/me")
                && (path.startsWith(apiPrefix + "/users")
                        || path.startsWith(apiPrefix + "/permissions")
                        || path.startsWith(apiPrefix + "/roles"))) return false;
        if (path.equals(apiPrefix + "/companies/onboarding/me")) {
            return roles.contains("CUSTOMER") && (verb.equals("GET") || verb.equals("POST"));
        }
        if (roles.contains("REVIEWER") && verb.equals("GET") && path.equals(apiPrefix + "/branches")) return true;
        if (path.startsWith(apiPrefix + "/users")
                || path.startsWith(apiPrefix + "/roles")
                || path.startsWith(apiPrefix + "/permissions")
                || path.startsWith(apiPrefix + "/companies")
                || path.startsWith(apiPrefix + "/branches")
                || path.startsWith(apiPrefix + "/staff")) {
            return path.equals(apiPrefix + "/users/me") || isOps || isSafety || isAuditor;
        }
        if (path.startsWith(apiPrefix + "/auth/hub-audit-logs")) {
            return verb.equals("GET") && (isHubMgr || roles.contains("HUB_AUDITOR"));
        }
        if (path.startsWith(apiPrefix + "/auth/hub-accounts")) {
            return isHubMgr || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
        }
        if (path.startsWith(apiPrefix + "/shipments")) {
            if (path.contains("/customer/")) {
                String[] customerPath = path.substring(path.indexOf("/customer/") + "/customer/".length())
                        .split("/", -1);
                if (customerPath.length != 1
                        && !(customerPath.length == 2
                                && Set.of("page", "summary").contains(customerPath[1]))) return false;
                String requestedCustomer = customerPath[0];
                return roles.contains("CUSTOMER")
                        && customerId != null
                        && !customerId.isBlank()
                        && requestedCustomer.equalsIgnoreCase(customerId);
            }
            if (verb.equals("POST") && path.equals(apiPrefix + "/shipments"))
                return roles.contains("CUSTOMER") || isOps;
            return verb.equals("GET") ? isOps || isAuditor || roles.contains("DRIVER") : isOps;
        }
        if (path.startsWith(apiPrefix + "/routing") || path.startsWith(apiPrefix + "/routes")) {
            if (verb.equals("GET")) {
                return isOps || isAuditor || roles.contains("DRIVER");
            }
            return isOps;
        }
        if (path.startsWith(apiPrefix + "/tracking")) {
            if (path.endsWith("/stream") && roles.contains("DRIVER") && !isOps) return false;
            if (path.contains("/reroute-proposals/") && path.endsWith("/decision")) return isOps;
            if (path.contains("/telemetry")) {
                return verb.equals("GET")
                        ? isOps || isSafety || isAuditor || roles.contains("DRIVER")
                        : roles.contains("DRIVER");
            }
            if (path.endsWith("/start")) return roles.contains("DRIVER");
            if (path.endsWith("/complete")) return isOps || roles.contains("DRIVER");
            if (!verb.equals("GET")) return isOps;
            return isOps || isSafety || isAuditor || roles.contains("DRIVER");
        }
        if (Set.of(apiPrefix + "/assets/customer/containers", apiPrefix + "/assets/customer/drivers/page")
                        .contains(path)
                && verb.equals("GET")) return roles.contains("CUSTOMER") && customerId != null && !customerId.isBlank();
        if (path.startsWith(apiPrefix + "/assets/quality-reviews"))
            return roles.contains("REVIEWER")
                    && (verb.equals("GET") && path.equals(apiPrefix + "/assets/quality-reviews/page")
                            || verb.equals("PATCH")
                                    && path.matches(apiPrefix + "/assets/quality-reviews/[^/]+/handling"));
        if (path.startsWith(apiPrefix + "/assets")) return authorizeAssets(apiPrefix, path, verb, roles);
        if (path.startsWith(apiPrefix + "/incidents")) {
            if (path.endsWith("/resolve") || path.contains("/demerits/") && path.endsWith("/review")) return isSafety;
            if (verb.equals("POST")) return roles.contains("DRIVER") || isOps || isSafety;
            if (verb.equals("GET")) return isOps || isSafety || roles.contains("DRIVER");
            return isOps || isSafety;
        }
        if (path.startsWith(apiPrefix + "/carbon/energy")) {
            if (verb.equals("GET")) return isOps || isAuditor || isSafety;
            if (path.endsWith("/estimate")) return isOps || isAuditor || isSafety;
            if (path.endsWith("/observations")) return isOps || roles.contains("DRIVER");
            return roles.contains("ADMIN") || isAuditor;
        }
        if (path.startsWith(apiPrefix + "/carbon")) {
            if (verb.equals("GET")) return isOps || isAuditor || roles.contains("CUSTOMER") || roles.contains("DRIVER");
            return isOps || isAuditor || roles.contains("DRIVER");
        }
        if (path.startsWith(apiPrefix + "/notifications")) {
            if (path.endsWith("/broadcast")) return isOps || isSafety;
            if (path.endsWith("/acknowledge")) return isOps || isSafety;
            if (path.equals(apiPrefix + "/notifications/email")) return false;
            return isOps || isSafety || roles.contains("DRIVER");
        }
        if (path.startsWith(apiPrefix + "/payments") || path.startsWith(apiPrefix + "/contracts")) {
            return roles.contains("CUSTOMER") || isOps;
        }
        if (path.startsWith(apiPrefix + "/hub-shipper")) {
            return isOps
                    || roles.contains("DRIVER")
                    || isHubMgr
                    || roles.contains("HUB_SHIPPER")
                    || roles.contains("SHIPPER")
                    || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
        }
        if (path.startsWith(apiPrefix + "/chat")) {
            return roles.contains("CUSTOMER")
                    || roles.contains("DRIVER")
                    || isOps
                    || isHubMgr
                    || roles.contains("HUB_SHIPPER")
                    || roles.contains("SHIPPER");
        }
        if (path.equals(apiPrefix + "/health")) return verb.equals("GET") && !roles.isEmpty();
        if (path.startsWith(apiPrefix + "/auth/")) {
            String action = path.substring((apiPrefix + "/auth/").length());
            return !roles.isEmpty()
                    && (Set.of("introspect", "chat-directory", "logout-all", "sessions", "change-password")
                                    .contains(action)
                            || (verb.equals("DELETE") && action.matches("sessions/[^/]+")));
        }
        if (path.equals(apiPrefix + "/applications") || path.startsWith(apiPrefix + "/applications/"))
            return roles.contains("REVIEWER")
                    && (verb.equals("GET")
                                    && (path.equals(apiPrefix + "/applications")
                                            || path.equals(apiPrefix + "/applications/page"))
                            || verb.equals("PATCH") && path.matches(apiPrefix + "/applications/[^/]+/stage")
                            || verb.equals("POST") && path.matches(apiPrefix + "/applications/[^/]+/(approve|reject)"));
        if (path.equals(apiPrefix + "/hub-iam") || path.startsWith(apiPrefix + "/hub-iam/")) {
            return isHubMgr || (verb.equals("GET") && roles.contains("HUB_AUDITOR"));
        }
        return false;
    }

    private static boolean authorizeAssets(String apiPrefix, String path, String verb, Set<String> roles) {
        boolean isOps = roles.contains("OPERATOR") || roles.contains("DISPATCHER");
        boolean isSafety = roles.contains("OPERATOR") || roles.contains("SAFETY_MANAGER");
        boolean isAuditor = roles.contains("OPERATOR") || roles.contains("ESG_AUDITOR");
        boolean isHubMgr = roles.contains("HUB_MANAGER");

        if (path.matches(apiPrefix + "/assets/warehouses(?:/.*)?")
                || path.matches(apiPrefix + "/assets/warehouse-releases(?:/.*)?")) {
            if (verb.equals("GET")) return isOps || roles.contains("CUSTOMER");
            if (path.equals(apiPrefix + "/assets/warehouses")) return false; // ADMIN is handled before this method.
            if (path.endsWith("/external-releases"))
                return verb.equals("POST") && (isOps || roles.contains("CUSTOMER"));
            return verb.equals("POST") && isOps;
        }
        if (path.matches(apiPrefix + "/assets/containers/[^/]+/manifest-receipt"))
            return verb.equals("POST") && (isOps || isHubMgr);

        if (path.equals(apiPrefix + "/assets/vehicle-fuels")
                || path.equals(apiPrefix + "/assets/vehicle-fuels/batch-optimize")
                || path.matches(apiPrefix + "/assets/vehicles/[^/]+/fuel-(profile|assessment)")) {
            boolean reader = isOps || isSafety || isAuditor;
            return (verb.equals("GET")
                            || (verb.equals("POST")
                                    && (path.endsWith("/fuel-assessment") || path.endsWith("/batch-optimize"))))
                    ? reader
                    : verb.equals("PUT") && (isOps || isSafety);
        }
        if (path.equals(apiPrefix + "/assets/fuel-stations")
                || path.matches(apiPrefix + "/assets/fuel-stations/[^/]+/(authorize|transactions)")
                || path.equals(apiPrefix + "/assets/fuel-transactions")
                || path.equals(apiPrefix + "/assets/container-fuel-units")) {
            if (verb.equals("GET")) {
                return isOps || isSafety || isAuditor;
            }
            return verb.equals("POST") && (isOps || isSafety);
        }

        if (path.matches(apiPrefix + "/assets/(containers|drivers|staff-drivers)/[^/]+/transport-history")) {
            return verb.equals("GET") && (isOps || isSafety);
        }
        // Container management needs the destination catalogue and manifest, not hub dispatch powers.
        if (verb.equals("GET")
                && (path.equals(apiPrefix + "/assets/shipper-hubs")
                        || path.equals(apiPrefix + "/assets/shipper-hubs/manifest-items"))
                && (isOps || isSafety)) {
            return true;
        }
        if (path.contains("/shipper-hubs") || path.contains("/shipper-handovers")) {
            if (verb.equals("GET"))
                return roles.contains("SHIPPER")
                        || isHubMgr
                        || roles.contains("DRIVER")
                        || roles.contains("HUB_SHIPPER")
                        || roles.contains("HUB_AUDITOR");
            return roles.contains("SHIPPER") || isHubMgr || roles.contains("DRIVER") || roles.contains("HUB_SHIPPER");
        }
        if (path.matches(apiPrefix + "/assets/containers/[^/]+/device-connection")) {
            return isOps || isSafety;
        }
        if (path.startsWith(apiPrefix + "/assets/drivers/dispatch-eligibility")) {
            return verb.equals("GET") && (isOps || isSafety);
        }
        if (path.equals(apiPrefix + "/assets/drivers/page"))
            return verb.equals("GET") && (isOps || isSafety || isAuditor);
        if (path.equals(apiPrefix + "/assets/drivers") && verb.equals("POST")) return false;
        if (path.contains("/inspections"))
            return verb.equals("GET") ? isSafety || roles.contains("DRIVER") : roles.contains("DRIVER");
        if (path.contains("/maintenances")) return isSafety;
        if (path.contains("/messages")) return roles.contains("CUSTOMER") || roles.contains("DRIVER") || isOps;
        if (path.endsWith("/reviewable-trips")) return verb.equals("GET") && roles.contains("CUSTOMER");
        if (path.contains("/reviews"))
            return verb.equals("GET")
                    ? roles.contains("CUSTOMER") || isOps
                    : verb.equals("POST") && roles.contains("CUSTOMER");
        if (path.contains("/containers") || path.contains("/drivers")) {
            if (!verb.equals("GET"))
                return isOps
                        || isSafety
                        || (roles.contains("DRIVER")
                                && path.contains("/containers")
                                && (path.contains("/epod") || path.contains("/telemetry")))
                        || (roles.contains("DRIVER") && path.contains("/drivers") && path.endsWith("/status"));
            return isOps || isSafety || roles.contains("DRIVER") || roles.contains("CUSTOMER") || isAuditor;
        }
        if (verb.equals("GET")) {
            return isOps || isSafety || roles.contains("DRIVER");
        }
        return isOps || isSafety;
    }
}
