package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.repository.custom.ContractMailWorkerRepositoryCustomImpl;
import com.ccadro.notification.repository.custom.PaymentEvidenceEmailWorkerRepositoryCustomImpl;
import com.ccadro.notification.repository.projection.EmailInbox;
import com.fasterxml.jackson.databind.ObjectMapper;

class DocumentEmailDeliveryTest {
    @Test
    void contractAcceptancePersistenceFailureDoesNotQueueAnotherSend() {
        var jdbc = mock(JdbcTemplate.class);
        var email = mock(TransactionalEmailService.class);
        var claims = mock(EmailDeliveryClaims.class);
        var id = UUID.randomUUID();
        var worker = new ContractMailWorker(
                new ContractMailWorkerRepositoryCustomImpl(jdbc), new ObjectMapper(), email, claims);
        ReflectionTestUtils.setField(worker, "portal", "https://example.invalid");
        when(email.isLiveProviderConfigured()).thenReturn(true);
        when(claims.claim(EmailInbox.CONTRACT, null))
                .thenReturn(List.of(Map.of(
                        "id",
                        id,
                        "payload_json",
                        "{\"contractNumber\":\"HD-QA\",\"recipientEmail\":\"qa@example.invalid\",\"pdf\":\"QA\"}",
                        "attempts",
                        0)));
        when(email.sendEmail(any()))
                .thenReturn(EmailDispatchResponse.builder()
                        .mode("LIVE")
                        .status("SENT")
                        .messageId("QA-ID")
                        .build());
        doThrow(new IllegalStateException("QA DB unavailable"))
                .when(jdbc)
                .update(contains("provider_message_id"), any(), any(), any(), eq(id));
        assertThrows(IllegalStateException.class, worker::deliver);
        verify(jdbc, never()).update(contains("next_attempt_at="), any(), any(), any(), any());
    }

    @Test
    void acceptedPaymentStatusCallbackRemainsDurableWhenKafkaFails() {
        var jdbc = mock(JdbcTemplate.class);
        var email = mock(TransactionalEmailService.class);
        var claims = mock(EmailDeliveryClaims.class);
        @SuppressWarnings("unchecked")
        var kafka = (KafkaTemplate<String, String>) mock(KafkaTemplate.class);
        var worker = new PaymentEvidenceEmailWorker(
                new PaymentEvidenceEmailWorkerRepositoryCustomImpl(jdbc), email, kafka, new ObjectMapper(), claims);
        var id = UUID.randomUUID();
        var claim = new EmailDeliveryClaims.StatusClaim(
                UUID.randomUUID(),
                0,
                Map.of("event_id", id, "status", "PROVIDER_ACCEPTED", "accepted_at", Timestamp.from(Instant.now())));
        when(claims.claimCallbacks()).thenReturn(List.of(claim));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("QA broker offline")));
        worker.publishStatusCallbacks();
        verify(jdbc, never()).update(contains("status_callback_pending=false"), eq(id));
        verify(claims).failCallback(claim);
        verify(claims, never()).completeCallback(any());
        verifyNoInteractions(email);
    }
}
