package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.notification.configuration.EmailProperties;
import com.ccadro.notification.dto.request.SendEmailRequest;
import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.repository.custom.BusinessEmailRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

class BusinessEmailServiceTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final TransactionalEmailService email = mock(TransactionalEmailService.class);
    final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    final EmailProperties properties = new EmailProperties();
    final ObjectMapper json = new ObjectMapper();
    final UUID id = UUID.randomUUID();
    BusinessEmailService service;
    Map<String, Object> row;

    @BeforeEach
    void setup() throws Exception {
        properties.setSenderName("QA workflow");
        properties.setSenderEmail("qa@example.invalid");
        service = new BusinessEmailService(
                new BusinessEmailRepositoryCustomImpl(jdbc),
                json,
                mock(KafkaTemplate.class),
                email,
                properties,
                manager,
                mock(JdbcRelayQueue.class));
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "portal", "https://example.invalid/customer");
        ReflectionTestUtils.setField(service, "processingTimeout", 120);
        ReflectionTestUtils.setField(service, "retrySeconds", 60);
        ReflectionTestUtils.setField(service, "maxAttempts", 10);
        when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        var payload = Map.of(
                "id",
                id.toString(),
                "eventType",
                "COMPANY_APPLICATION_RECEIVED",
                "reference",
                "APP-QA",
                "recipientEmail",
                "qa@example.invalid",
                "data",
                Map.of("companyName", "<script>unsafe</script>"));
        row = Map.of("id", id, "attempts", 0, "payload_json", json.writeValueAsString(payload));
    }

    void pending() {
        when(email.isLiveProviderConfigured()).thenReturn(true);
        when(jdbc.queryForList(contains("SELECT * FROM business_email_inbox"))).thenReturn(List.of(row));
    }

    @Test
    void sandboxRetainsQueuedMessages() {
        service.deliver();
        verify(email, never()).sendEmail(any());
        verify(jdbc, never()).queryForList(contains("SELECT * FROM business_email_inbox"));
    }

    @Test
    void providerAcceptanceIsStoredWithMessageId() {
        pending();
        when(email.sendEmail(any()))
                .thenReturn(EmailDispatchResponse.builder()
                        .mode("LIVE")
                        .status("SENT")
                        .messageId("msg-qa")
                        .build());
        service.deliver();
        verify(jdbc).update(contains("status='SENT'"), eq("msg-qa"), eq(id));
        var request = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(email).sendEmail(request.capture());
        assertEquals(id.toString(), request.getValue().getIdempotencyKey());
        assertFalse(request.getValue().getHtmlContent().contains("<script>"));
        assertTrue(request.getValue().getHtmlContent().contains("&lt;script&gt;"));
    }

    @Test
    void uncertainProviderAcknowledgementRequiresReview() {
        pending();
        when(email.sendEmail(any()))
                .thenReturn(EmailDispatchResponse.builder()
                        .mode("LIVE")
                        .status("REVIEW_REQUIRED")
                        .build());
        service.deliver();
        verify(jdbc).update(contains("Provider acknowledgement requires review"), eq(id));
        verify(jdbc, never()).update(contains("next_attempt_at=now()+"), any(), any(), any());
    }

    @Test
    void databaseFailureAfterSendingDoesNotScheduleAnAutomaticResend() {
        pending();
        when(email.sendEmail(any()))
                .thenReturn(EmailDispatchResponse.builder()
                        .mode("LIVE")
                        .status("SENT")
                        .messageId("msg-qa")
                        .build());
        doThrow(new DataAccessResourceFailureException("QA unavailable"))
                .when(jdbc)
                .update(contains("status='SENT'"), eq("msg-qa"), eq(id));
        assertThrows(DataAccessResourceFailureException.class, () -> service.deliver());
        verify(jdbc, never()).update(contains("next_attempt_at=now()+"), any(), any(), any());
    }

    @Test
    void rejectsUnsupportedEventsAndNonAdminInspection() throws Exception {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.accept(
                        "{\"id\":\"" + id + "\",\"eventType\":\"UNKNOWN\",\"recipientEmail\":\"qa@example.invalid\"}"));
        assertThrows(ResponseStatusException.class, () -> service.jobs("ROLE_CUSTOMER"));
        assertThrows(ResponseStatusException.class, () -> service.jobs("ROLE_ADMINISTRATOR"));
    }

    @Test
    void acceptedEmailCannotBeRetriedAsFailed() {
        when(jdbc.queryForList("SELECT status FROM business_email_inbox WHERE id=? FOR UPDATE", id))
                .thenReturn(List.of(Map.of("status", "SENT")));
        assertThrows(
                ResponseStatusException.class,
                () -> service.retry(id, "admin", "ROLE_ADMIN", new BusinessEmailService.Retry(true, "QA-REF")));
        verify(jdbc, never()).update(contains("INSERT INTO business_email_retry_audit"), any(), any(), any(), any());
    }

    @Test
    void brokerFailureKeepsDurableEventPendingForRecovery() throws Exception {
        var event = Map.<String, Object>of(
                "id",
                id,
                "attempts",
                0,
                "aggregate_reference",
                "QA-COMPANY",
                "event_type",
                "COMPANY_APPLICATION_RECEIVED",
                "recipient_email",
                "qa@example.invalid",
                "payload_json",
                "{}");
        @SuppressWarnings("unchecked")
        var kafka = (KafkaTemplate<String, String>) mock(KafkaTemplate.class);
        var queue = mock(JdbcRelayQueue.class);
        var claim = new JdbcRelayQueue.Claim(JdbcRelayQueue.Queue.BUSINESS, UUID.randomUUID(), event);
        when(queue.claim(JdbcRelayQueue.Queue.BUSINESS)).thenReturn(List.of(claim));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Synthetic broker failure")));
        service = new BusinessEmailService(
                new BusinessEmailRepositoryCustomImpl(jdbc), json, kafka, email, properties, manager, queue);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "topic", "audit.business");
        ReflectionTestUtils.setField(service, "maxAttempts", 10);
        ReflectionTestUtils.setField(service, "retrySeconds", 60);
        service.publish();
        verify(queue).fail(claim, 10, 60, "Kafka publication unavailable");
        verify(queue, never()).complete(any(), any());
    }

    @Test
    void documentRetryRequiresProviderReviewAndCannotResendAcceptedMail() {
        for (String kind : List.of("CONTRACT", "PAYMENT")) {
            String table = "PAYMENT".equals(kind) ? "payment_email_inbox" : "contract_mail_inbox";
            when(jdbc.queryForList(contains("SELECT status FROM " + table), eq(id)))
                    .thenReturn(List.of(Map.of("status", "REVIEW_REQUIRED")));
            assertThrows(
                    ResponseStatusException.class,
                    () -> service.retry(
                            id, "reviewer", "ROLE_ADMIN", new BusinessEmailService.Retry(false, "QA reference", kind)));
            service.retry(
                    id,
                    "reviewer",
                    "ROLE_ADMIN",
                    new BusinessEmailService.Retry(true, "QA provider confirms safe retry", kind));
            verify(jdbc).update(contains("UPDATE " + table + " SET status='PENDING'"), eq(id));
            when(jdbc.queryForList(contains("SELECT status FROM " + table), eq(id)))
                    .thenReturn(List.of(Map.of("status", "PROVIDER_ACCEPTED")));
            assertThrows(
                    ResponseStatusException.class,
                    () -> service.retry(
                            id, "reviewer", "ROLE_ADMIN", new BusinessEmailService.Retry(true, "QA reference", kind)));
        }
    }
}
