package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;

import com.ccadro.notification.repository.custom.EmailDeliveryClaimsRepositoryCustomImpl;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class CallbackClaimSqlTest {
    JdbcTemplate jdbc;
    EmailDeliveryClaims claims;
    UUID id;

    @BeforeEach
    void setup() {
        var ds = new DriverManagerDataSource(
                System.getenv("MYSQL_TEST_URL"),
                System.getenv("MYSQL_TEST_USER"),
                System.getenv("MYSQL_TEST_PASSWORD"));
        jdbc = new JdbcTemplate(ds);
        claims = new EmailDeliveryClaims(
                new EmailDeliveryClaimsRepositoryCustomImpl(jdbc), new DataSourceTransactionManager(ds));
        id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " payment_email_inbox(event_id,recipient_email,subject,snapshot_json,snapshot_sha256,html_content,html_sha256,status,status_callback_pending)"
                        + " VALUES(?,'qa@example.invalid','Synthetic','{}',?,'Synthetic',?,'PROVIDER_ACCEPTED',true)",
                id.toString(),
                "a".repeat(64),
                "b".repeat(64));
    }

    @AfterEach
    void cleanup() {
        jdbc.update(
                "UPDATE payment_email_inbox SET"
                        + " status='FAILED',status_callback_pending=false,callback_claim_token=NULL,callback_claimed_at=NULL"
                        + " WHERE event_id=?",
                id.toString());
    }

    @Test
    void staleCallbackCannotClearNewerStatusAndClaimsAreExclusive() {
        var first = claims.claimCallbacks().stream()
                .filter(c -> c.row().get("event_id").toString().equals(id.toString()))
                .findFirst()
                .orElseThrow();
        assertTrue(claims.claimCallbacks().isEmpty());
        jdbc.update("UPDATE payment_email_inbox SET status='REVIEW_REQUIRED' WHERE event_id=?", id.toString());
        claims.completeCallback(first);
        assertTrue(jdbc.queryForObject(
                "SELECT status_callback_pending FROM payment_email_inbox WHERE event_id=?",
                Boolean.class,
                id.toString()));
        var current = claims.claimCallbacks().get(0);
        assertTrue(current.version() > first.version());
        claims.completeCallback(first); // late old worker cannot touch the new token
        assertTrue(claims.claimCallbacks().isEmpty());
        claims.completeCallback(current);
        assertFalse(jdbc.queryForObject(
                "SELECT status_callback_pending FROM payment_email_inbox WHERE event_id=?",
                Boolean.class,
                id.toString()));
    }
}
