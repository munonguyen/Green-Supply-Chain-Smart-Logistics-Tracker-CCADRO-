package com.ccadro.gateway.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class ProductionSafetyGuardTest {
    private ApplicationContextRunner production() {
        return new ApplicationContextRunner()
                .withUserConfiguration(ProductionSafetyGuard.class)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("production"))
                .withPropertyValues("gateway.security.allow-query-bearer=false");
    }

    @Test
    void validProductionConfigurationStarts() {
        production().run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void inheritedEnvironmentCannotReenableUrlCredentials() {
        production()
                .withInitializer(context -> context.getEnvironment()
                        .getPropertySources()
                        .addFirst(new SystemEnvironmentPropertySource(
                                "legacy-environment", Map.of("GATEWAY_SECURITY_ALLOW_QUERY_BEARER", "true"))))
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Production requires gateway.security.allow-query-bearer=false"));
    }

    @Test
    void disabledAdmissionCannotBeUsedInProduction() {
        production()
                .withPropertyValues("gateway.security.rate-limit-enabled=false")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Production requires gateway.security.rate-limit-enabled=true"));
    }

    @Test
    void developmentCompatibilityIsUnaffected() {
        new ApplicationContextRunner()
                .withUserConfiguration(ProductionSafetyGuard.class)
                .run(context -> assertThat(context).doesNotHaveBean(ProductionSafetyGuard.class));
    }
}
