package com.ccadro.identity.configuration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "ccadro.otp")
public class OtpProperties {
    private int ttlSeconds = 300;
    private int cooldownSeconds = 60;
    private int maxAttempts = 5;
    private int maxSendsPerHour = 10;
    private int maxVerifyPer15Min = 15;
    private int verificationTokenTtlSeconds = 600;
    private String hmacSecret = "";
    private boolean requireOnRegister = false;
    private boolean exposeSandboxCode = true;
    private String notificationServiceUrl = "http://localhost:8087";
}
