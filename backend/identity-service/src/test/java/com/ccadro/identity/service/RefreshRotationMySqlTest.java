package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.identity.dto.request.RefreshTokenRequest;
import com.ccadro.identity.entity.*;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.repository.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*(?:_ci|warehouse_fix_).*")
@SpringJUnitConfig(RefreshRotationMySqlTest.Config.class)
class RefreshRotationMySqlTest {
  @Configuration
  @EnableAutoConfiguration
  @EntityScan(basePackageClasses = UserSession.class)
  @EnableJpaRepositories(
      basePackageClasses = UserSessionRepository.class,
      includeFilters =
          @ComponentScan.Filter(
              type = FilterType.ASSIGNABLE_TYPE,
              classes = UserSessionRepository.class),
      excludeFilters =
          @ComponentScan.Filter(
              type = FilterType.REGEX,
              pattern = "^(?!.*UserSessionRepository$).*"))
  static class Config {
    @Bean
    UserRepository users() {
      return mock(UserRepository.class);
    }

    @Bean
    HubIamAccountRepository hubs() {
      return mock(HubIamAccountRepository.class);
    }

    @Bean
    InvalidatedTokenRepository invalid() {
      return mock(InvalidatedTokenRepository.class);
    }

    @Bean
    HubAuthAuditLogRepository audit() {
      return mock(HubAuthAuditLogRepository.class);
    }

    @Bean
    RoleRepository roles() {
      return mock(RoleRepository.class);
    }

    @Bean
    PasswordEncoder passwords() {
      return mock(PasswordEncoder.class);
    }

    @Bean
    AuthenticationService auth(
        UserRepository users,
        InvalidatedTokenRepository invalid,
        HubIamAccountRepository hubs,
        HubAuthAuditLogRepository audit,
        RoleRepository roles,
        PasswordEncoder passwords,
        UserSessionRepository sessions) {
      return new AuthenticationService(
          users, invalid, hubs, audit, roles, passwords, sessions, null);
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    r.add("spring.datasource.url", () -> System.getenv("MYSQL_TEST_URL"));
    r.add("spring.datasource.username", () -> System.getenv("MYSQL_TEST_USER"));
    r.add("spring.datasource.password", () -> System.getenv("MYSQL_TEST_PASSWORD"));
    r.add("spring.datasource.hikari.transaction-isolation", () -> "TRANSACTION_READ_COMMITTED");
    r.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    r.add("spring.jpa.properties.hibernate.type.preferred_uuid_jdbc_type", () -> "CHAR");
    r.add("spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type", () -> "TIMESTAMP");
    r.add("spring.jpa.properties.hibernate.jdbc.time_zone", () -> "UTC");
    r.add("eureka.client.enabled", () -> false);
    r.add("spring.main.allow-bean-definition-overriding", () -> true);
    r.add(
        "jwt.signerKey",
        () -> "test-isolated-key-64-characters-minimum-012345678901234567890123456789");
  }

  @Autowired AuthenticationService auth;
  @Autowired UserSessionRepository sessions;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  UserSession session;
  String raw;

  @BeforeEach
  void setup() throws Exception {
    raw = UUID.randomUUID().toString();
    session =
        UserSession.builder()
            .id(UUID.randomUUID())
            .familyId(UUID.randomUUID())
            .username("rotation_qa")
            .refreshTokenHash(
                HexFormat.of()
                    .formatHex(
                        MessageDigest.getInstance("SHA-256")
                            .digest(raw.getBytes(StandardCharsets.UTF_8))))
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();
    sessions.saveAndFlush(session);
    when(users.findByUsername("rotation_qa"))
        .thenReturn(
            Optional.of(
                User.builder()
                    .username("rotation_qa")
                    .status("ACTIVE")
                    .roles(Set.of(Role.builder().name("ADMIN").build()))
                    .build()));
  }

  @AfterEach
  void cleanup() {
    sessions.deleteById(session.getId());
  }

  @Test
  void oldestConsumedTokenStillRevokesFamilyAfterSeveralRotations() {
    String next = raw;
    for (int i = 0; i < 3; i++)
      next = auth.refreshAccessToken(new RefreshTokenRequest(next), null, null).getRefreshToken();
    assertEquals(
        3,
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM refresh_token_history WHERE session_id=?",
            Integer.class,
            session.getId().toString()));
    assertThrows(
        AppException.class,
        () -> auth.refreshAccessToken(new RefreshTokenRequest(raw), null, null));
    assertTrue(sessions.findById(session.getId()).orElseThrow().isRevoked());
  }

  @Test
  void simultaneousRefreshHasOneWinnerAndReuseRevocationPersists() throws Exception {
    var pool = Executors.newFixedThreadPool(2);
    var gate = new CountDownLatch(1);
    try {
      Callable<Boolean> refresh =
          () -> {
            gate.await();
            try {
              auth.refreshAccessToken(new RefreshTokenRequest(raw), null, null);
              return true;
            } catch (AppException reused) {
              return false;
            }
          };
      var one = pool.submit(refresh);
      var two = pool.submit(refresh);
      gate.countDown();
      assertNotEquals(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS));
      assertTrue(sessions.findById(session.getId()).orElseThrow().isRevoked());
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM refresh_token_history WHERE session_id=?",
              Integer.class,
              session.getId().toString()));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void legacyEpochRequiresLoginAndCannotBeSilentlyUpgraded() {
    session.setRotationHistoryReady(false);
    sessions.saveAndFlush(session);
    assertThrows(
        AppException.class,
        () -> auth.refreshAccessToken(new RefreshTokenRequest(raw), null, null));
    assertEquals(
        "ROTATION_SECURITY_UPGRADE",
        sessions.findById(session.getId()).orElseThrow().getRevokeReason());
  }
}
