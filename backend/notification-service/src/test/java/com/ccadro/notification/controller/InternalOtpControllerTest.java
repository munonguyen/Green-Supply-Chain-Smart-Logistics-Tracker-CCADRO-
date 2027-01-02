package com.ccadro.notification.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpSendRequest;
import com.ccadro.notification.dto.otp.InternalOtpVerifyRequest;
import com.ccadro.notification.dto.otp.InternalOtpVerifyResponse;
import com.ccadro.notification.service.OtpEmailTemplateRenderer;
import com.ccadro.notification.service.TransactionalEmailService;
import com.ccadro.notification.service.TransactionalSmsService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class InternalOtpControllerTest {

    @Test
    void rejectsMissingOrWrongInternalToken() {
        InternalOtpController controller = new InternalOtpController(
                mock(TransactionalEmailService.class),
                mock(TransactionalSmsService.class),
                "secret-token");

        InternalOtpSendRequest req = InternalOtpSendRequest.builder()
                .channel("EMAIL")
                .target("user@example.com")
                .otpCode("123456")
                .purpose("REGISTER")
                .build();

        assertThrows(ResponseStatusException.class, () -> controller.send(null, req));
        assertThrows(ResponseStatusException.class, () -> controller.send("wrong", req));
    }

    @Test
    void routesEmailAndSmsOtpRequests() {
        TransactionalEmailService emailService = mock(TransactionalEmailService.class);
        TransactionalSmsService smsService = mock(TransactionalSmsService.class);
        when(emailService.sendEmail(any())).thenReturn(EmailDispatchResponse.builder()
                .provider("BREVO_TRANSACTIONAL_API")
                .mode("SANDBOX")
                .status("SIMULATED_NO_API_KEY")
                .messageId("mail-1")
                .dispatchedAt(Instant.now())
                .build());
        when(smsService.sendSms(any(), any(), any())).thenReturn(InternalOtpDispatchResponse.builder()
                .channel("SMS")
                .provider("ESMS")
                .mode("SANDBOX")
                .status("SIMULATED_NO_API_KEY")
                .messageId("sms-1")
                .dispatchedAt(Instant.now())
                .build());

        InternalOtpController controller = new InternalOtpController(emailService, smsService, "secret-token");

        InternalOtpDispatchResponse emailRes = controller.send("secret-token", InternalOtpSendRequest.builder()
                .channel("EMAIL")
                .target("user@example.com")
                .otpCode("654321")
                .purpose("REGISTER")
                .ttlMinutes(5)
                .build());
        assertEquals("EMAIL", emailRes.getChannel());
        assertEquals("BREVO_TRANSACTIONAL_API", emailRes.getProvider());
        verify(emailService).sendEmail(any());

        InternalOtpDispatchResponse smsRes = controller.send("secret-token", InternalOtpSendRequest.builder()
                .channel("SMS")
                .target("0901234567")
                .otpCode("112233")
                .purpose("FORGOT_PASSWORD")
                .ttlMinutes(5)
                .build());
        assertEquals("SMS", smsRes.getChannel());
        assertEquals("ESMS", smsRes.getProvider());
        verify(smsService).sendSms(any(), any(), any());
    }

    @Test
    void rendersProfessionalOtpEmailAndEscapesUserInput() {
        String html = OtpEmailTemplateRenderer.renderHtml(
                "REGISTER",
                "482910",
                5,
                "<script>alert('xss')</script>",
                "OTP-REF-01");

        assertTrue(html.contains("LOGIVERN"));
        assertTrue(html.contains("GREEN SUPPLY CHAIN &amp; LOGISTICS"));
        assertTrue(html.contains("482910"));
        assertTrue(html.contains("Hiệu lực trong 5 phút"));
        assertTrue(html.contains("OTP-REF-01"));
        assertTrue(html.contains("ĐĂNG KÝ TÀI KHOẢN"));
        assertFalse(html.contains("<script>alert('xss')</script>"));
        assertTrue(html.contains("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;"));
        assertEquals("Logivern — Mã OTP xác thực đăng ký tài khoản",
                OtpEmailTemplateRenderer.resolveSubject("REGISTER"));
    }

    @Test
    void routesAndAuthorizesInternalVerifyEndpoint() {
        TransactionalSmsService smsService = mock(TransactionalSmsService.class);
        when(smsService.verifyExternalOtp("EOTP", "req-99", "482913", "0901234567", null))
                .thenReturn(InternalOtpVerifyResponse.builder()
                        .verified(true)
                        .status("OK")
                        .remainingAttempts(0)
                        .build());

        InternalOtpController controller = new InternalOtpController(
                mock(TransactionalEmailService.class),
                smsService,
                "secret-token");

        InternalOtpVerifyRequest req = InternalOtpVerifyRequest.builder()
                .provider("EOTP")
                .requestId("req-99")
                .otpCode("482913")
                .phone("0901234567")
                .build();

        assertThrows(ResponseStatusException.class, () -> controller.verify("wrong", req));
        InternalOtpVerifyResponse res = controller.verify("secret-token", req);
        assertTrue(res.isVerified());
        assertEquals("OK", res.getStatus());
        verify(smsService).verifyExternalOtp("EOTP", "req-99", "482913", "0901234567", null);
    }
}
