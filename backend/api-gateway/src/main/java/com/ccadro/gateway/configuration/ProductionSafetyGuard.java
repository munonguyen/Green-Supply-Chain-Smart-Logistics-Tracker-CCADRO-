package com.ccadro.gateway.configuration;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Profile defaults must not be silently weakened by an inherited development environment. */
@Component
@Profile("production")
public final class ProductionSafetyGuard implements InitializingBean {
    private final Environment environment;

    public ProductionSafetyGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        if (environment.getProperty("gateway.security.allow-query-bearer", Boolean.class, true))
            throw new IllegalStateException("Production requires gateway.security.allow-query-bearer=false");
        if (!environment.getProperty("gateway.security.rate-limit-enabled", Boolean.class, true))
            throw new IllegalStateException("Production requires gateway.security.rate-limit-enabled=true");
    }
}
