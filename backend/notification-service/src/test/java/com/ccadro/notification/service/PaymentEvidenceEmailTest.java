package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.dto.request.PaymentEvidenceRequest;
import com.ccadro.notification.dto.request.SendEmailRequest;
import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.repository.custom.PaymentEvidenceEmailWorkerRepositoryCustomImpl;
import com.ccadro.notification.repository.custom.PaymentEvidenceInboxRepositoryCustomImpl;
import com.ccadro.notification.repository.projection.EmailInbox;
import com.fasterxml.jackson.databind.ObjectMapper;

class PaymentEvidenceEmailTest {
    @Test
    void rejectsTamperedEvidenceBeforePersisting() {
        var jdbc = mock(JdbcTemplate.class);
        var inbox = new PaymentEvidenceInbox(new PaymentEvidenceInboxRepositoryCustomImpl(jdbc));
        var request = new PaymentEvidenceRequest(
                "a@example.com", "receipt", "{}", "0".repeat(64), "<p>hello</p>", "0".repeat(64));
        assertThrows(ResponseStatusException.class, () -> inbox.accept(UUID.randomUUID(), request));
        verifyNoInteractions(jdbc);
    }

    @Test
    void sandboxRemainsQueuedAndProviderFailureIsRetried() {
        var jdbc = mock(JdbcTemplate.class);
        var email = mock(TransactionalEmailService.class);
        var claims = mock(EmailDeliveryClaims.class);
        doAnswer(i -> {
                    ((Runnable) i.getArgument(0)).run();
                    return null;
                })
                .when(claims)
                .complete(any());
        var worker = new PaymentEvidenceEmailWorker(
                new PaymentEvidenceEmailWorkerRepositoryCustomImpl(jdbc), email, null, new ObjectMapper(), claims);
        worker.deliver();
        verifyNoInteractions(jdbc);
        when(email.isLiveProviderConfigured()).thenReturn(true);
        var row = new HashMap<String, Object>();
        row.put("event_id", UUID.randomUUID());
        row.put("attempts", 0);
        row.put("recipient_email", "a@example.com");
        row.put("subject", "receipt");
        row.put("html_content", "<p>saved</p>");
        row.put("snapshot_json", "{}");
        row.put("snapshot_sha256", "a");
        row.put("html_sha256", "b");
        when(claims.claim(EmailInbox.PAYMENT, null)).thenReturn(List.of(row));
        when(email.sendEmail(any())).thenThrow(new IllegalStateException("provider unavailable"));
        worker.deliver();
        assertTrue(mockingDetails(jdbc).getInvocations().stream().anyMatch(i -> Arrays.toString(i.getRawArguments())
                .replaceAll("\\s+", "")
                .contains("UPDATEpayment_email_inboxSETstatus=?")));
    }

    @Test
    void successfulProviderAcceptanceIncludesStoredAttachmentsAndAudit() {
        var jdbc = mock(JdbcTemplate.class);
        var email = mock(TransactionalEmailService.class);
        var claims = mock(EmailDeliveryClaims.class);
        doAnswer(i -> {
                    ((Runnable) i.getArgument(0)).run();
                    return null;
                })
                .when(claims)
                .complete(any());
        var worker = new PaymentEvidenceEmailWorker(
                new PaymentEvidenceEmailWorkerRepositoryCustomImpl(jdbc), email, null, new ObjectMapper(), claims);
        when(email.isLiveProviderConfigured()).thenReturn(true);
        var row = new HashMap<String, Object>();
        row.put("event_id", UUID.randomUUID());
        row.put("attempts", 0);
        row.put("recipient_email", "a@example.com");
        row.put("subject", "receipt");
        row.put("html_content", "<p>saved</p>");
        row.put("snapshot_json", "{}");
        row.put("snapshot_sha256", "a");
        row.put("html_sha256", "b");
        when(claims.claim(EmailInbox.PAYMENT, null)).thenReturn(List.of(row));
        when(email.sendEmail(any())).thenAnswer(inv -> {
            SendEmailRequest r = inv.getArgument(0);
            assertEquals(1, r.getAttachments().size());
            assertTrue(r.getAttachments().get(0).get("name").endsWith(".zip"));
            assertEquals(row.get("event_id").toString(), r.getIdempotencyKey());
            try (var zip = new ZipInputStream(new ByteArrayInputStream(
                    Base64.getDecoder().decode(r.getAttachments().get(0).get("content"))))) {
                assertEquals("evidence.json", zip.getNextEntry().getName());
                assertEquals("{}", new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
            return EmailDispatchResponse.builder()
                    .mode("LIVE")
                    .status("SENT")
                    .messageId("<provider-id>")
                    .build();
        });
        worker.deliver();
        assertTrue(mockingDetails(jdbc).getInvocations().stream()
                .anyMatch(i -> i.getRawArguments()[0].toString().contains("status='PROVIDER_ACCEPTED'")));
    }
}
