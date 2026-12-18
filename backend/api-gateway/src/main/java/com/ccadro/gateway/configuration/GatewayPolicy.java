package com.ccadro.gateway.configuration;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** Deployment policy shared by pre-auth and post-auth protection. No request-derived labels. */
@Component
@ConfigurationProperties(prefix = "gateway.security")
@Getter
@Setter
public class GatewayPolicy implements InitializingBean {
    private boolean rateLimitEnabled = true;
    private int authRequests = 30;
    private int registerRequests = 5;
    private int refreshRequests = 60;
    private int webhookRequests = 120;
    private int publicRequests = 120;
    private int peerRequests = 12000;
    private int userRequests = 120;
    private int deviceRequests = 600;
    private int authBurst = 15;
    private int registerBurst = 3;
    private int refreshBurst = 20;
    private int webhookBurst = 30;
    private int publicBurst = 30;
    private int peerBurst = 1000;
    private int userBurst = 30;
    private int deviceBurst = 100;
    private int writeRequests = 60;
    private int writeBurst = 15;
    private int reviewRequests = 20;
    private int reviewBurst = 5;
    private int applicationRequests = 10;
    private int applicationBurst = 3;
    private int lookupRequests = 30;
    private int lookupBurst = 5;
    private Duration quotaWindow = Duration.ofMinutes(1);
    private long maxBodyBytes = 10 * 1024 * 1024;
    private long uploadBodyBytes = 25 * 1024 * 1024;
    private long webhookBodyBytes = 1024 * 1024;
    private int maxUriBytes = 8192;
    private Duration identityDeadline = Duration.ofSeconds(5);
    private boolean allowQueryBearer = true;
    private List<String> allowedOrigins =
            List.of("http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:5174", "http://127.0.0.1:5174");

    public record Rule(String group, int requests, int burst) {}

    public Rule ingressRule(String path, String method) {
        if (path.equals("/api/v1/auth/token")) return new Rule("auth-peer", authRequests, authBurst);
        if (path.equals("/api/v1/auth/register")) return new Rule("register-peer", registerRequests, registerBurst);
        if (path.equals("/api/v1/auth/refresh")) return new Rule("refresh-peer", refreshRequests, refreshBurst);
        if (path.startsWith("/api/v1/payments/webhook/"))
            return new Rule("webhook-peer", webhookRequests, webhookBurst);
        if (path.startsWith("/api/v1/assets/device-ingest/"))
            return new Rule("device-peer", deviceRequests, deviceBurst);
        if (path.equals("/api/v1/careers/apply") && method.equals("POST"))
            return new Rule("application-peer", applicationRequests, applicationBurst);
        if (path.equals("/api/v1/careers/status")) return new Rule("lookup-peer", lookupRequests, lookupBurst);
        if (path.startsWith("/api/v1/careers/")) return new Rule("public-peer", publicRequests, publicBurst);
        return new Rule("edge-peer", peerRequests, peerBurst);
    }

    public Rule principalRule(String path, String method) {
        if (path.equals("/api/v1/tracking/telemetry") && method.equals("POST"))
            return new Rule("principal-telemetry", deviceRequests, deviceBurst);
        if (method.equals("GET") || method.equals("HEAD")) return new Rule("principal-read", userRequests, userBurst);
        if (path.startsWith("/api/v1/applications/") || path.startsWith("/api/v1/assets/quality-reviews/"))
            return new Rule("principal-review", reviewRequests, reviewBurst);
        return new Rule("principal-write", writeRequests, writeBurst);
    }

    @Override
    public void afterPropertiesSet() {
        if (authRequests < 1
                || registerRequests < 1
                || refreshRequests < 1
                || webhookRequests < 1
                || publicRequests < 1
                || peerRequests < 1
                || userRequests < 1
                || deviceRequests < 1
                || quotaWindow.toSeconds() < 1
                || quotaWindow.toSeconds() > 3600
                || maxBodyBytes < 1
                || uploadBodyBytes < maxBodyBytes
                || webhookBodyBytes < 1
                || maxUriBytes < 1024
                || identityDeadline.isNegative()
                || identityDeadline.isZero()) throw new IllegalArgumentException("Invalid gateway resource policy");
        int[][] buckets = {
            {authRequests, authBurst},
            {registerRequests, registerBurst},
            {refreshRequests, refreshBurst},
            {webhookRequests, webhookBurst},
            {publicRequests, publicBurst},
            {peerRequests, peerBurst},
            {userRequests, userBurst},
            {deviceRequests, deviceBurst},
            {writeRequests, writeBurst},
            {reviewRequests, reviewBurst},
            {applicationRequests, applicationBurst},
            {lookupRequests, lookupBurst}
        };
        for (int[] bucket : buckets)
            if (bucket[0] < 1 || bucket[1] < 1 || bucket[1] > bucket[0])
                throw new IllegalArgumentException("Burst must be within 1..requests");
        for (String origin : allowedOrigins) {
            URI uri = URI.create(origin);
            if (!List.of("http", "https").contains(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty()))
                throw new IllegalArgumentException("CORS requires exact HTTP origins without paths or wildcards");
        }
    }
}
