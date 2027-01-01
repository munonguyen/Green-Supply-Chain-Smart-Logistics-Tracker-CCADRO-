package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ccadro.notification.configuration.SmsProperties;
import com.ccadro.notification.dto.otp.InternalOtpDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpVerifyResponse;
import com.ccadro.notification.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TransactionalSmsServiceTest {

    @Test
    void normalizesVietnamesePhoneNumbers() {
        SmsProperties props = new SmsProperties();
        TransactionalSmsService service = new TransactionalSmsService(props, RestClient.builder());

        assertEquals("0901234567", service.normalizeVietnamPhone("+84 901-234.567", false));
        assertEquals("84901234567", service.normalizeVietnamPhone("0901 234 567", true));
        assertEquals("0901234567", service.normalizeVietnamPhone("84901234567", false));
        assertThrows(AppException.class, () -> service.normalizeVietnamPhone("12345", false));
    }

    @Test
    void fallsBackToSandboxWhenNoCredentialsConfigured() {
        SmsProperties props = new SmsProperties();
        props.setProvider("ESMS");
        TransactionalSmsService service = new TransactionalSmsService(props, RestClient.builder());

        assertFalse(service.isLiveProviderConfigured());
        InternalOtpDispatchResponse res = service.sendSms("0901234567", "OTP 123456", "ref-1");
        assertEquals("SMS", res.getChannel());
        assertEquals("ESMS", res.getProvider());
        assertEquals("SANDBOX", res.getMode());
        assertEquals("SIMULATED_NO_API_KEY", res.getStatus());
        assertTrue(res.getMessageId().startsWith("sandbox-sms-"));
    }

    @Test
    void detectsLiveConfigurationForSpeedSmsAndEotp() {
        SmsProperties props = new SmsProperties();
        props.setProvider("SPEEDSMS");
        props.setSpeedsmsAccessToken("tok_test");
        TransactionalSmsService service = new TransactionalSmsService(props, RestClient.builder());
        assertTrue(service.isLiveProviderConfigured());
        assertEquals("SPEEDSMS", service.normalizedProvider());

        props.setProvider("EOTP");
        props.setEotpApiKey("eo_live_test");
        props.setEotpApiSecret("eo_sec_test");
        assertTrue(service.isLiveProviderConfigured());
        assertEquals("EOTP", service.normalizedProvider());

        props.setMode("SANDBOX");
        assertFalse(service.isLiveProviderConfigured());
    }

    @Test
    void sendsEotpLiveAndSandboxWithDualKeyHeaders() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SmsProperties props = new SmsProperties();
        props.setProvider("EOTP");
        props.setEotpBaseUrl("https://eotp.com.vn/api/v1");
        props.setEotpApiKey("eo_live_1234567890abcdef");
        props.setEotpApiSecret("eo_sec_1234567890abcdef1234567890abcdef");
        props.setEotpSandbox(true);
        props.setEotpPopupEnabled(false);

        server.expect(requestTo("https://eotp.com.vn/api/v1/otp/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Api-Key", "eo_live_1234567890abcdef"))
                .andExpect(header("X-Api-Secret", "eo_sec_1234567890abcdef1234567890abcdef"))
                .andRespond(withSuccess(
                        "{\"ok\":true,\"request_id\":\"req123\",\"status\":\"sent\",\"sandbox\":true,\"sandbox_code\":\"482913\"}",
                        MediaType.APPLICATION_JSON));

        TransactionalSmsService service = new TransactionalSmsService(props, builder.build());
        InternalOtpDispatchResponse res = service.sendSms("0901234567", "ignored", "ref-eotp");
        assertEquals("EOTP", res.getProvider());
        assertEquals("SANDBOX", res.getMode());
        assertEquals("req123", res.getMessageId());
        assertTrue(res.isExternalManaged());
        assertEquals("482913", res.getSandboxCode());
        server.verify();
    }

    @Test
    void createsEotpPopupSessionAndVerifiesPopupResultWithPhoneMatch() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SmsProperties props = new SmsProperties();
        props.setProvider("EOTP");
        props.setEotpBaseUrl("https://eotp.com.vn/api/v1");
        props.setEotpApiKey("eo_live_popup");
        props.setEotpApiSecret("eo_sec_popup");
        props.setEotpSandbox(true);
        props.setEotpPopupEnabled(true);

        server.expect(requestTo("https://eotp.com.vn/api/v1/popup/session"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Api-Key", "eo_live_popup"))
                .andExpect(header("X-Api-Secret", "eo_sec_popup"))
                .andRespond(withSuccess(
                        "{\"ok\":true,\"session\":\"eops_abc123\",\"request_id\":\"req-pop-1\",\"sandbox\":true,\"sandbox_code\":\"112233\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://eotp.com.vn/api/v1/popup/result"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"ok\":true,\"verified\":true,\"phone_e164\":\"+84901234567\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://eotp.com.vn/api/v1/popup/result"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"ok\":true,\"verified\":true,\"phone_e164\":\"+84909999999\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://eotp.com.vn/api/v1/popup/result"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error\":\"invalid_result\"}"));

        TransactionalSmsService service = new TransactionalSmsService(props, builder.build());
        InternalOtpDispatchResponse sent = service.sendSms("0901234567", "ignored", "ref-pop");
        assertEquals("eops_abc123", sent.getPopupSession());
        assertEquals("req-pop-1", sent.getMessageId());
        assertTrue(sent.isExternalManaged());

        InternalOtpVerifyResponse ok = service.verifyExternalOtp("EOTP", "req-pop-1", null, "0901234567", "eopr_ok");
        assertTrue(ok.isVerified());
        assertEquals("OK", ok.getStatus());

        InternalOtpVerifyResponse mismatch = service.verifyExternalOtp("EOTP", "req-pop-1", null, "0901234567", "eopr_wrong_phone");
        assertFalse(mismatch.isVerified());
        assertEquals("NOT_FOUND", mismatch.getStatus());

        InternalOtpVerifyResponse invalid = service.verifyExternalOtp("EOTP", "req-pop-1", null, "0901234567", "eopr_expired");
        assertFalse(invalid.isVerified());
        assertEquals("NOT_FOUND", invalid.getStatus());

        server.verify();
    }

    @Test
    void verifiesEotpStatusesCorrectly() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SmsProperties props = new SmsProperties();
        props.setProvider("EOTP");
        props.setEotpBaseUrl("https://eotp.com.vn/api/v1");
        props.setEotpApiKey("eo_live_test");
        props.setEotpApiSecret("eo_sec_test");

        server.expect(requestTo("https://eotp.com.vn/api/v1/otp/verify"))
                .andRespond(withSuccess("{\"ok\":true,\"verified\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://eotp.com.vn/api/v1/otp/verify"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error\":\"wrong_code\",\"attempts_left\":4}"));
        server.expect(requestTo("https://eotp.com.vn/api/v1/otp/verify"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error\":\"too_many_attempts\"}"));
        server.expect(requestTo("https://eotp.com.vn/api/v1/otp/verify"))
                .andRespond(withStatus(HttpStatus.GONE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error\":\"expired\"}"));

        TransactionalSmsService service = new TransactionalSmsService(props, builder.build());

        InternalOtpVerifyResponse ok = service.verifyExternalOtp("EOTP", "req1", "482913", "0901234567");
        assertTrue(ok.isVerified());
        assertEquals("OK", ok.getStatus());

        InternalOtpVerifyResponse wrong = service.verifyExternalOtp("EOTP", "req1", "000000", "0901234567");
        assertFalse(wrong.isVerified());
        assertEquals("INVALID", wrong.getStatus());
        assertEquals(4, wrong.getRemainingAttempts());

        InternalOtpVerifyResponse locked = service.verifyExternalOtp("EOTP", "req1", "000000", "0901234567");
        assertEquals("LOCKED", locked.getStatus());

        InternalOtpVerifyResponse expired = service.verifyExternalOtp("EOTP", "req1", "482913", "0901234567");
        assertEquals("NOT_FOUND", expired.getStatus());

        server.verify();
    }
}
