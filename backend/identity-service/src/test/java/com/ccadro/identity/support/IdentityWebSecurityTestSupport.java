package com.ccadro.identity.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.ccadro.identity.configuration.SecurityConfig;
import com.ccadro.identity.controller.*;
import com.ccadro.identity.dto.response.IntrospectResponse;
import com.ccadro.identity.exception.GlobalExceptionHandler;
import com.ccadro.identity.mapper.HubIamAccountMapper;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.security.*;
import com.ccadro.identity.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringJUnitConfig(IdentityWebSecurityTestSupport.WebConfig.class)
@WebAppConfiguration
public abstract class IdentityWebSecurityTestSupport {
    @Autowired
    protected WebApplicationContext context;

    @Autowired
    protected AuthenticationService authentication;

    @Autowired
    protected UserService users;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected JobApplicationService recruitment;

    @Autowired
    protected BranchService branches;

    @Autowired
    protected RoleService roles;

    @Autowired
    protected DashboardSummaryService dashboard;

    @Autowired
    protected HubIamAccountService hubAccounts;

    @Autowired
    protected SystemHealthService systemHealth;

    protected MockMvc mvc;

    @BeforeEach
    void configureSecurityBoundary() {
        reset(
                authentication,
                users,
                userRepository,
                recruitment,
                branches,
                roles,
                dashboard,
                hubAccounts,
                systemHealth);
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
    }

    protected void actor(String username, String scope) {
        when(authentication.introspect(any()))
                .thenReturn(IntrospectResponse.builder()
                        .valid(true)
                        .username(username)
                        .scope(scope)
                        .sessionId("test-session")
                        .assignedHubCode("HUB-A")
                        .build());
    }

    @Configuration
    @EnableWebMvc
    @Import({
        SecurityConfig.class,
        SecurityErrorHandler.class,
        IdentityAuthorization.class,
        GlobalExceptionHandler.class,
        UserController.class,
        BranchController.class,
        RoleController.class,
        PermissionController.class,
        JobApplicationController.class,
        StaffProfileController.class,
        CompanyController.class,
        CompanyApplicationController.class,
        DashboardSummaryController.class,
        AdminSystemController.class,
        PagedListController.class,
        HubIamController.class,
        com.ccadro.identity.service.HubIamApplicationService.class,
        AuthController.class,
        BrowserSessionService.class,
        ChatDirectoryService.class
    })
    public static class WebConfig {
        @Bean
        ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        AuthenticationService authentication() {
            return mock(AuthenticationService.class);
        }

        @Bean
        UserService users() {
            return mock(UserService.class);
        }

        @Bean
        UserRepository userRepository() {
            return mock(UserRepository.class);
        }

        @Bean
        JobApplicationService recruitment() {
            return mock(JobApplicationService.class);
        }

        @Bean
        BranchService branches() {
            return mock(BranchService.class);
        }

        @Bean
        RoleService roles() {
            return mock(RoleService.class);
        }

        @Bean
        PermissionService permissions() {
            return mock(PermissionService.class);
        }

        @Bean
        StaffProfileService staff() {
            return mock(StaffProfileService.class);
        }

        @Bean
        CompanyService companies() {
            return mock(CompanyService.class);
        }

        @Bean
        CompanyApplicationService companyApplications() {
            return mock(CompanyApplicationService.class);
        }

        @Bean
        DashboardSummaryService dashboard() {
            return mock(DashboardSummaryService.class);
        }

        @Bean
        IdentityListQueryService listQueries() {
            return mock(IdentityListQueryService.class);
        }

        @Bean
        HubIamAccountService hubAccounts() {
            return mock(HubIamAccountService.class);
        }

        @Bean
        HubIamAccountMapper hubMapper() {
            return mock(HubIamAccountMapper.class);
        }

        @Bean
        SystemHealthService systemHealth() {
            return mock(SystemHealthService.class);
        }

        @Bean
        RefreshTokenCookie cookies() {
            return new RefreshTokenCookie(false);
        }
    }
}
