package com.ccadro.identity.configuration;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
public final class ProductionSafetyGuard implements InitializingBean {
    private final Environment environment;

    public ProductionSafetyGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        if (!environment.getProperty("ccadro.security.secure-cookies", Boolean.class, false))
            throw new IllegalStateException("Production requires ccadro.security.secure-cookies=true");
        if (environment.getProperty("jwt.signerKey", "").getBytes(StandardCharsets.UTF_8).length < 64)
            throw new IllegalStateException("Production requires a JWT signing key of at least 64 bytes");
    }
}
