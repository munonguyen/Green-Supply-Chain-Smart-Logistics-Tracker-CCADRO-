package com.ccadro.notification.controller;

import com.ccadro.notification.dto.request.SendEmailRequest;
import com.ccadro.notification.dto.response.EmailDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpSendRequest;
import com.ccadro.notification.dto.otp.InternalOtpVerifyRequest;
import com.ccadro.notification.dto.otp.InternalOtpVerifyResponse;
import com.ccadro.notification.service.OtpEmailTemplateRenderer;
import com.ccadro.notification.service.TransactionalEmailService;
import com.ccadro.notification.service.TransactionalSmsService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/otp")
public class InternalOtpController {
    private final TransactionalEmailService emailService;
    private final TransactionalSmsService smsService;
    private final String internalToken;

    public InternalOtpController(
            TransactionalEmailService emailService,
            TransactionalSmsService smsService,
            @Value("${ccadro.internal-token:}") String internalToken) {
        this.emailService = emailService;
        this.smsService = smsService;
        this.internalToken = internalToken != null ? internalToken : "";
    }

    private void authorize(String supplied) {
        if (internalToken.isBlank()
                || supplied == null
                || !MessageDigest.isEqual(
                        internalToken.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    @GetMapping("/status")
    public Map<String, Object> status(
            @RequestHeader(value = "X-Internal-Token", required = false) String supplied) {
        authorize(supplied);
        return Map.of(
                "email", emailService.getProviderStatus(),
                "sms", smsService.getProviderStatus());
    }

    @PostMapping("/send")
    public InternalOtpDispatchResponse send(
            @RequestHeader(value = "X-Internal-Token", required = false) String supplied,
            @Valid @RequestBody InternalOtpSendRequest request) {
        authorize(supplied);
        String channel = request.getChannel().trim().toUpperCase(Locale.ROOT);
        String purpose = request.getPurpose().trim().toUpperCase(Locale.ROOT);

        if ("SMS".equals(channel)) {
            String smsContent = "[Logivern] Ma OTP xac thuc cua ban la "
                    + request.getOtpCode()
                    + " (hieu luc "
                    + request.getTtlMinutes()
                    + " phut). Khong chia se ma nay.";
            return smsService.sendSms(request.getTarget(), smsContent, request.getReferenceCode());
        }

        String subject = OtpEmailTemplateRenderer.resolveSubject(purpose);
        String htmlContent = OtpEmailTemplateRenderer.renderHtml(
                purpose,
                request.getOtpCode(),
                request.getTtlMinutes(),
                request.getRecipientName(),
                request.getReferenceCode());
        SendEmailRequest emailRequest = new SendEmailRequest();
        emailRequest.setToEmail(request.getTarget().trim());
        emailRequest.setToName(request.getRecipientName());
        emailRequest.setSubject(subject);
        emailRequest.setHtmlContent(htmlContent);
        emailRequest.setReferenceCode(request.getReferenceCode());
        emailRequest.setCategory("AUTH_OTP");
        EmailDispatchResponse emailRes = emailService.sendEmail(emailRequest);

        return InternalOtpDispatchResponse.builder()
                .channel("EMAIL")
                .provider(emailRes.getProvider())
                .mode(emailRes.getMode())
                .status(emailRes.getStatus())
                .messageId(emailRes.getMessageId())
                .detail(emailRes.getDetail())
                .dispatchedAt(emailRes.getDispatchedAt())
                .build();
    }

    @PostMapping("/verify")
    public InternalOtpVerifyResponse verify(
            @RequestHeader(value = "X-Internal-Token", required = false) String supplied,
            @Valid @RequestBody InternalOtpVerifyRequest request) {
        authorize(supplied);
        return smsService.verifyExternalOtp(
                request.getProvider(),
                request.getRequestId(),
                request.getOtpCode(),
                request.getPhone(),
                request.getPopupResult());
    }
}
