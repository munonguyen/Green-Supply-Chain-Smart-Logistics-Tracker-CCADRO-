package com.ccadro.identity.configuration;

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
                .withPropertyValues("ccadro.security.secure-cookies=true", "jwt.signerKey=" + "s".repeat(64));
    }

    @Test
    void validProductionConfigurationStarts() {
        production().run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void environmentCannotDowngradeRefreshCookies() {
        production()
                .withInitializer(context -> context.getEnvironment()
                        .getPropertySources()
                        .addFirst(new SystemEnvironmentPropertySource(
                                "legacy-environment", Map.of("CCADRO_SECURITY_SECURE_COOKIES", "false"))))
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Production requires ccadro.security.secure-cookies=true"));
    }

    @Test
    void shortSigningKeyStopsBeforeServingRequests() {
        production().withPropertyValues("jwt.signerKey=short-test-key").run(context -> assertThat(
                        context.getStartupFailure())
                .hasRootCauseMessage("Production requires a JWT signing key of at least 64 bytes"));
    }
}
