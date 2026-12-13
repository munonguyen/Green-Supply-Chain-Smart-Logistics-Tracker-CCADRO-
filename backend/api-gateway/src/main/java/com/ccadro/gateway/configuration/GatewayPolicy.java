package com.ccadro.gateway.configuration;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Deployment policy shared by pre-auth and post-auth protection. No request-derived labels. */
@Component
@ConfigurationProperties(prefix = "gateway.security")
@Getter
@Setter
public class GatewayPolicy implements InitializingBean {
  private boolean rateLimitEnabled = true;
  private int authRequests = 5;
  private int registerRequests = 5;
  private int refreshRequests = 30;
  private int webhookRequests = 120;
  private int publicRequests = 300;
  private int peerRequests = 12000;
  private int userRequests = 120;
  private int deviceRequests = 600;
  private Duration quotaWindow = Duration.ofMinutes(1);
  private long maxBodyBytes = 10 * 1024 * 1024;
  private long uploadBodyBytes = 25 * 1024 * 1024;
  private long webhookBodyBytes = 1024 * 1024;
  private int maxUriBytes = 8192;
  private Duration identityDeadline = Duration.ofSeconds(5);
  private boolean allowQueryBearer = true;
  private List<String> allowedOrigins =
      List.of(
          "http://localhost:5173",
          "http://127.0.0.1:5173",
          "http://localhost:5174",
          "http://127.0.0.1:5174");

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
        || identityDeadline.isZero())
      throw new IllegalArgumentException("Invalid gateway resource policy");
    for (String origin : allowedOrigins) {
      URI uri = URI.create(origin);
      if (!List.of("http", "https").contains(uri.getScheme())
          || uri.getHost() == null
          || uri.getUserInfo() != null
          || uri.getQuery() != null
          || uri.getFragment() != null
          || (uri.getPath() != null && !uri.getPath().isEmpty()))
        throw new IllegalArgumentException(
            "CORS requires exact HTTP origins without paths or wildcards");
    }
  }
}
