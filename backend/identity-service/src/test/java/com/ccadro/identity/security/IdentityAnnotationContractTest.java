package com.ccadro.identity.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

import com.ccadro.identity.controller.*;

class IdentityAnnotationContractTest {
    @Test
    void privateEndpointsDeclareAuthorizationAndNeverAcceptForwardedIdentityAsACredential() {
        var controllers = List.of(
                AuthController.class,
                UserController.class,
                BranchController.class,
                StaffProfileController.class,
                CompanyController.class,
                CompanyApplicationController.class,
                JobApplicationController.class,
                HubIamController.class,
                RoleController.class,
                PermissionController.class,
                PagedListController.class,
                DashboardSummaryController.class,
                AdminDataController.class,
                AdminSystemController.class);
        var publicAuth = Set.of("authenticate", "refresh", "introspect", "logout", "registerCustomer");
        for (var controller : controllers)
            for (var method : controller.getDeclaredMethods()) {
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) continue;
                if (controller == AuthController.class && publicAuth.contains(method.getName())) continue;
                assertTrue(
                        AnnotatedElementUtils.hasAnnotation(method, PreAuthorize.class)
                                || AnnotatedElementUtils.hasAnnotation(controller, PreAuthorize.class),
                        method.toString());
                for (var parameter : method.getParameters()) {
                    var header = parameter.getAnnotation(RequestHeader.class);
                    if (header != null)
                        assertFalse(
                                (header.value() + header.name()).toLowerCase().contains("x-auth-"), method.toString());
                }
            }
    }
}
