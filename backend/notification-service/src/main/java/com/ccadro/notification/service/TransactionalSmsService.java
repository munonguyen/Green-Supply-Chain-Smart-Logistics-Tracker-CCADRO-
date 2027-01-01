package com.ccadro.notification.service;

import com.ccadro.notification.configuration.SmsProperties;
import com.ccadro.notification.dto.otp.InternalOtpDispatchResponse;
import com.ccadro.notification.dto.otp.InternalOtpVerifyResponse;
import com.ccadro.notification.exception.AppException;
import com.ccadro.notification.exception.ErrorCode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Vietnamese SMS/Zalo/Voice OTP gateway supporting ViHAT eOTP (eotp.com.vn), eSMS.vn,
 * and SpeedSMS.vn REST APIs, with automatic SANDBOX fallback when credentials are missing.
 */
@Service
@Slf4j
public class TransactionalSmsService {
    private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^(0|84)(3|5|7|8|9)\\d{8}$");
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();
    private static final String PROVIDER_EOTP = "EOTP";
    private static final String PROVIDER_SPEEDSMS = "SPEEDSMS";
    private static final String PROVIDER_ESMS = "ESMS";

    private final SmsProperties smsProperties;
    private final RestClient restClient;

    @Autowired
    public TransactionalSmsService(SmsProperties smsProperties, RestClient.Builder restClientBuilder) {
        this.smsProperties = smsProperties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        // eOTP docs recommend >= 35s read timeout for synchronous multi-channel fallback.
        factory.setReadTimeout(35000);
        this.restClient = restClientBuilder.requestFactory(factory).build();
    }

    TransactionalSmsService(SmsProperties smsProperties, RestClient restClient) {
        this.smsProperties = smsProperties;
        this.restClient = restClient;
    }

    public String normalizedProvider() {
        String p = smsProperties.getProvider();
        if (p == null) {
            return PROVIDER_ESMS;
        }
        String upper = p.trim().toUpperCase(Locale.ROOT);
        if (PROVIDER_EOTP.equals(upper)) {
            return PROVIDER_EOTP;
        }
        if (PROVIDER_SPEEDSMS.equals(upper)) {
            return PROVIDER_SPEEDSMS;
        }
        return PROVIDER_ESMS;
    }

    public boolean isLiveProviderConfigured() {
        if ("SANDBOX".equalsIgnoreCase(smsProperties.getMode())) {
            return false;
        }
        String provider = normalizedProvider();
        if (PROVIDER_EOTP.equals(provider)) {
            return notBlank(smsProperties.getEotpApiKey()) && notBlank(smsProperties.getEotpApiSecret());
        }
        if (PROVIDER_SPEEDSMS.equals(provider)) {
            return notBlank(smsProperties.getSpeedsmsAccessToken());
        }
        return notBlank(smsProperties.getEsmsApiKey()) && notBlank(smsProperties.getEsmsSecretKey());
    }

    public Map<String, Object> getProviderStatus() {
        String provider = normalizedProvider();
        boolean live = isLiveProviderConfigured();
        List<String> missing = new ArrayList<>();
        if ("SANDBOX".equalsIgnoreCase(smsProperties.getMode())) {
            missing.add("CCADRO_SMS_MODE");
        }
        if (PROVIDER_EOTP.equals(provider)) {
            if (!notBlank(smsProperties.getEotpApiKey())) {
                missing.add("EASYOTP_API_KEY");
            }
            if (!notBlank(smsProperties.getEotpApiSecret())) {
                missing.add("EASYOTP_API_SECRET");
            }
        } else if (PROVIDER_SPEEDSMS.equals(provider)) {
            if (!notBlank(smsProperties.getSpeedsmsAccessToken())) {
                missing.add("CCADRO_SPEEDSMS_ACCESS_TOKEN");
            }
        } else {
            if (!notBlank(smsProperties.getEsmsApiKey())) {
                missing.add("CCADRO_ESMS_API_KEY");
            }
            if (!notBlank(smsProperties.getEsmsSecretKey())) {
                missing.add("CCADRO_ESMS_SECRET_KEY");
            }
        }
        return Map.of(
                "provider", provider,
                "mode", live ? (PROVIDER_EOTP.equals(provider) && smsProperties.isEotpSandbox() ? "SANDBOX" : "LIVE") : "SANDBOX",
                "configured", live,
                "missingConfiguration", missing,
                "thirdPartyRequired", true,
                "note", live
                        ? "Đã cấu hình cổng OTP " + provider + "."
                        : "Đang chạy ở chế độ SANDBOX (chưa có khóa API " + provider + ").");
    }

    /**
     * Normalizes Vietnamese mobile numbers to either local ("0xxxxxxxxx") or international ("84xxxxxxxxx").
     */
    public String normalizeVietnamPhone(String raw, boolean internationalPrefix) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Số điện thoại không được để trống");
        }
        String digits = raw.replaceAll("[\\s.\\-()]", "");
        if (digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        if (!VN_PHONE_PATTERN.matcher(digits).matches()) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT,
                    "Số điện thoại Việt Nam không hợp lệ (ví dụ: 0901234567 hoặc +84901234567)");
        }
        if (internationalPrefix) {
            return digits.startsWith("0") ? "84" + digits.substring(1) : digits;
        }
        return digits.startsWith("84") ? "0" + digits.substring(2) : digits;
    }

    public InternalOtpDispatchResponse sendSms(String rawPhone, String content, String referenceCode) {
        String provider = normalizedProvider();
        String phoneLocal = normalizeVietnamPhone(rawPhone, false);
        String phoneIntl = normalizeVietnamPhone(rawPhone, true);

        if (!isLiveProviderConfigured()) {
            String sandboxId = "sandbox-sms-" + UUID.randomUUID().toString().substring(0, 8);
            log.info("[SMS SANDBOX] provider={} ref={}", provider, referenceCode);
            return InternalOtpDispatchResponse.builder()
                    .channel("SMS")
                    .provider(provider)
                    .mode("SANDBOX")
                    .status("SIMULATED_NO_API_KEY")
                    .messageId(sandboxId)
                    .detail("SMS OTP đang ở chế độ mô phỏng SANDBOX (chưa cấu hình API key " + provider + ").")
                    .dispatchedAt(Instant.now())
                    .build();
        }

        if (PROVIDER_EOTP.equals(provider)) {
            return sendViaEotp(phoneLocal);
        }
        if (PROVIDER_SPEEDSMS.equals(provider)) {
            return sendViaSpeedSms(phoneIntl, content);
        }
        return sendViaEsms(phoneLocal, content);
    }

    public InternalOtpVerifyResponse verifyExternalOtp(
            String provider, String requestId, String otpCode, String rawPhone) {
        return verifyExternalOtp(provider, requestId, otpCode, rawPhone, null);
    }

    public InternalOtpVerifyResponse verifyExternalOtp(
            String provider, String requestId, String otpCode, String rawPhone, String popupResult) {
        if (!PROVIDER_EOTP.equalsIgnoreCase(provider != null ? provider.trim() : "")) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Nhà cung cấp xác minh OTP ngoài không hợp lệ");
        }
        if (!notBlank(smsProperties.getEotpApiKey()) || !notBlank(smsProperties.getEotpApiSecret())) {
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Chưa cấu hình EASYOTP_API_KEY / EASYOTP_API_SECRET");
        }
        if (notBlank(popupResult)) {
            return verifyEotpPopupResult(popupResult.trim(), rawPhone);
        }
        if (!notBlank(requestId) || !notBlank(otpCode)) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Thiếu requestId hoặc mã OTP để xác minh.");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("request_id", requestId.trim());
        payload.put("code", otpCode.trim());
        if (notBlank(rawPhone)) {
            payload.put("phone", normalizeVietnamPhone(rawPhone, false));
            payload.put("country_code", "84");
        }

        String url = trimTrailingSlash(smsProperties.getEotpBaseUrl()) + "/otp/verify";
        try {
            Map<String, Object> body = restClient.post()
                    .uri(url)
                    .header("X-Api-Key", smsProperties.getEotpApiKey().trim())
                    .header("X-Api-Secret", smsProperties.getEotpApiSecret().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            boolean verified = body != null && Boolean.TRUE.equals(body.get("verified"));
            return InternalOtpVerifyResponse.builder()
                    .verified(verified)
                    .status(verified ? "OK" : "INVALID")
                    .remainingAttempts(0)
                    .detail(verified ? "eOTP xác minh thành công." : "Mã OTP không chính xác.")
                    .build();
        } catch (RestClientResponseException ex) {
            Map<String, Object> errorBody = parseJsonSafely(ex.getResponseBodyAsString());
            String errorCode = errorBody.get("error") != null ? String.valueOf(errorBody.get("error")) : "";
            return switch (errorCode) {
                case "wrong_code" -> InternalOtpVerifyResponse.builder()
                        .verified(false)
                        .status("INVALID")
                        .remainingAttempts(parseIntOrDefault(errorBody.get("attempts_left"), 0))
                        .detail("Mã OTP không chính xác.")
                        .build();
                case "too_many_attempts" -> InternalOtpVerifyResponse.builder()
                        .verified(false)
                        .status("LOCKED")
                        .remainingAttempts(0)
                        .detail("Nhập sai quá số lần quy định, mã OTP đã bị hủy.")
                        .build();
                case "expired", "not_found" -> InternalOtpVerifyResponse.builder()
                        .verified(false)
                        .status("NOT_FOUND")
                        .remainingAttempts(0)
                        .detail("Mã OTP đã hết hạn hoặc không tồn tại.")
                        .build();
                default -> {
                    log.error("Lỗi xác minh OTP qua eOTP: http={} error={}", ex.getStatusCode().value(), errorCode);
                    throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, mapEotpErrorMessage(errorCode));
                }
            };
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Lỗi kết nối eOTP /otp/verify: {}", ex.getMessage());
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không thể xác minh OTP qua cổng eOTP.");
        }
    }

    private InternalOtpVerifyResponse verifyEotpPopupResult(String resultToken, String expectedPhone) {
        String url = trimTrailingSlash(smsProperties.getEotpBaseUrl()) + "/popup/result";
        try {
            Map<String, Object> body = restClient.post()
                    .uri(url)
                    .header("X-Api-Key", smsProperties.getEotpApiKey().trim())
                    .header("X-Api-Secret", smsProperties.getEotpApiSecret().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("result", resultToken))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            boolean verified = body != null && Boolean.TRUE.equals(body.get("verified"));
            if (!verified) {
                return InternalOtpVerifyResponse.builder()
                        .verified(false)
                        .status("NOT_FOUND")
                        .remainingAttempts(0)
                        .detail("Phiên xác thực popup eOTP không hợp lệ hoặc đã hết hạn.")
                        .build();
            }
            if (notBlank(expectedPhone)) {
                String remotePhone = body.get("phone_e164") != null ? String.valueOf(body.get("phone_e164")) : "";
                if (!notBlank(remotePhone)
                        || !normalizeVietnamPhone(expectedPhone, false).equals(normalizeVietnamPhone(remotePhone, false))) {
                    return InternalOtpVerifyResponse.builder()
                            .verified(false)
                            .status("NOT_FOUND")
                            .remainingAttempts(0)
                            .detail("Số điện thoại xác thực trong popup không khớp.")
                            .build();
                }
            }
            return InternalOtpVerifyResponse.builder()
                    .verified(true)
                    .status("OK")
                    .remainingAttempts(0)
                    .detail("eOTP Popup xác minh thành công.")
                    .build();
        } catch (RestClientResponseException ex) {
            Map<String, Object> errorBody = parseJsonSafely(ex.getResponseBodyAsString());
            String errorCode = errorBody.get("error") != null ? String.valueOf(errorBody.get("error")) : "";
            if ("invalid_result".equals(errorCode) || ex.getStatusCode().value() == 404) {
                return InternalOtpVerifyResponse.builder()
                        .verified(false)
                        .status("NOT_FOUND")
                        .remainingAttempts(0)
                        .detail("Kết quả xác thực popup eOTP không hợp lệ hoặc đã hết hạn.")
                        .build();
            }
            log.error("Lỗi xác minh eOTP /popup/result: http={} error={}", ex.getStatusCode().value(), errorCode);
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, mapEotpErrorMessage(errorCode));
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Lỗi kết nối eOTP /popup/result: {}", ex.getMessage());
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không thể xác nhận kết quả popup eOTP.");
        }
    }

    private InternalOtpDispatchResponse sendViaEotp(String phoneLocal) {
        boolean usePopup = smsProperties.isEotpPopupEnabled();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("phone", phoneLocal);
        payload.put("country_code", "84");
        if (usePopup) {
            payload.put("lang", "vi");
        }
        if (notBlank(smsProperties.getEotpChannel())) {
            payload.put("channel", smsProperties.getEotpChannel().trim());
        }
        if (smsProperties.isEotpSandbox()) {
            payload.put("sandbox", true);
        }

        String path = usePopup ? "/popup/session" : "/otp/send";
        String url = trimTrailingSlash(smsProperties.getEotpBaseUrl()) + path;
        try {
            Map<String, Object> body = restClient.post()
                    .uri(url)
                    .header("X-Api-Key", smsProperties.getEotpApiKey().trim())
                    .header("X-Api-Secret", smsProperties.getEotpApiSecret().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            boolean ok = body != null && Boolean.TRUE.equals(body.get("ok"));
            if (!ok) {
                String errorCode = body != null && body.get("error") != null ? String.valueOf(body.get("error")) : "";
                throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, mapEotpErrorMessage(errorCode));
            }
            String requestId = body.get("request_id") != null ? String.valueOf(body.get("request_id")) : "";
            String popupSession = (usePopup && body.get("session") != null)
                    ? String.valueOf(body.get("session"))
                    : null;
            boolean sandbox = Boolean.TRUE.equals(body.get("sandbox")) || smsProperties.isEotpSandbox();
            String sandboxCode = (sandbox && body.get("sandbox_code") != null)
                    ? String.valueOf(body.get("sandbox_code"))
                    : null;
            String remoteStatus = body.get("status") != null ? String.valueOf(body.get("status")).toUpperCase(Locale.ROOT) : "SENT";

            return InternalOtpDispatchResponse.builder()
                    .channel("SMS")
                    .provider(PROVIDER_EOTP)
                    .mode(sandbox ? "SANDBOX" : "LIVE")
                    .status(sandbox ? "SANDBOX_SENT" : remoteStatus)
                    .messageId(requestId)
                    .detail(sandbox
                            ? "eOTP Sandbox đã tạo phiên OTP mô phỏng."
                            : "eOTP.com.vn đã tiếp nhận yêu cầu gửi OTP.")
                    .externalManaged(true)
                    .sandboxCode(sandboxCode)
                    .popupSession(popupSession)
                    .dispatchedAt(Instant.now())
                    .build();
        } catch (RestClientResponseException ex) {
            Map<String, Object> errorBody = parseJsonSafely(ex.getResponseBodyAsString());
            String errorCode = errorBody.get("error") != null ? String.valueOf(errorBody.get("error")) : "";
            log.warn("eOTP {} rejected: http={} error={}", path, ex.getStatusCode().value(), errorCode);
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, mapEotpErrorMessage(errorCode));
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Lỗi gửi OTP qua eOTP {}: {}", path, ex.getMessage());
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không thể gửi OTP qua cổng eOTP.com.vn");
        }
    }

    private static String mapEotpErrorMessage(String errorCode) {
        return switch (errorCode) {
            case "insufficient_balance" -> "Số dư ví eOTP không đủ để gửi OTP.";
            case "quota_exceeded" -> "Đã vượt hạn mức OTP tháng của tài khoản eOTP.";
            case "daily_quota_exceeded" -> "Đã vượt hạn mức OTP ngày của tài khoản eOTP.";
            case "invalid_phone" -> "Số điện thoại không hợp lệ theo định dạng eOTP.";
            case "project_not_active" -> "Dự án eOTP chưa được duyệt hoặc đang tạm ngưng.";
            case "invalid_api_key", "invalid_api_secret" -> "Khóa API eOTP (X-Api-Key / X-Api-Secret) không hợp lệ.";
            case "auth_rate_limited" -> "Tạm thời bị giới hạn xác thực eOTP do sai khóa nhiều lần.";
            default -> "eOTP từ chối yêu cầu" + (errorCode.isBlank() ? "." : " (" + errorCode + ").");
        };
    }

    private static String trimTrailingSlash(String url) {
        if (url == null || url.isBlank()) {
            return "https://eotp.com.vn/api/v1";
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static Map<String, Object> parseJsonSafely(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            return ERROR_MAPPER.readValue(raw, new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private static int parseIntOrDefault(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private InternalOtpDispatchResponse sendViaEsms(String phoneLocal, String content) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ApiKey", smsProperties.getEsmsApiKey().trim());
        payload.put("SecretKey", smsProperties.getEsmsSecretKey().trim());
        payload.put("Phone", phoneLocal);
        payload.put("Content", content);
        payload.put("SmsType", notBlank(smsProperties.getEsmsSmsType()) ? smsProperties.getEsmsSmsType().trim() : "2");
        payload.put("Sandbox", "0");
        if (notBlank(smsProperties.getEsmsBrandname())) {
            payload.put("Brandname", smsProperties.getEsmsBrandname().trim());
        }

        try {
            Map<String, Object> body = restClient.post()
                    .uri(smsProperties.getEsmsUrl().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String codeResult = body != null && body.get("CodeResult") != null
                    ? String.valueOf(body.get("CodeResult"))
                    : "";
            if (!"100".equals(codeResult)) {
                String errorMessage = body != null && body.get("ErrorMessage") != null
                        ? String.valueOf(body.get("ErrorMessage"))
                        : "CodeResult=" + codeResult;
                throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "eSMS từ chối gửi OTP: " + errorMessage);
            }
            String messageId = body.get("SMSID") != null ? String.valueOf(body.get("SMSID")) : "";
            return InternalOtpDispatchResponse.builder()
                    .channel("SMS")
                    .provider("ESMS")
                    .mode("LIVE")
                    .status("SENT")
                    .messageId(messageId)
                    .detail("eSMS.vn đã tiếp nhận tin nhắn OTP.")
                    .dispatchedAt(Instant.now())
                    .build();
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Lỗi gửi SMS OTP qua eSMS: {}", ex.getMessage());
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không thể gửi SMS OTP qua cổng eSMS.vn");
        }
    }

    private InternalOtpDispatchResponse sendViaSpeedSms(String phoneIntl, String content) {
        String credentials = smsProperties.getSpeedsmsAccessToken().trim() + ":x";
        String basicAuth = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", List.of(phoneIntl));
        payload.put("content", content);
        payload.put("sms_type", smsProperties.getSpeedsmsType());
        if (notBlank(smsProperties.getSpeedsmsSender())) {
            payload.put("sender", smsProperties.getSpeedsmsSender().trim());
        }

        try {
            Map<String, Object> body = restClient.post()
                    .uri(smsProperties.getSpeedsmsUrl().trim())
                    .header(HttpHeaders.AUTHORIZATION, basicAuth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String status = body != null && body.get("status") != null
                    ? String.valueOf(body.get("status")).toLowerCase(Locale.ROOT)
                    : "";
            if (!"success".equals(status)) {
                String message = body != null && body.get("message") != null
                        ? String.valueOf(body.get("message"))
                        : status;
                throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "SpeedSMS từ chối gửi OTP: " + message);
            }
            String tranId = "";
            if (body.get("data") instanceof Map<?, ?> data && data.get("tranId") != null) {
                tranId = String.valueOf(data.get("tranId"));
            }
            return InternalOtpDispatchResponse.builder()
                    .channel("SMS")
                    .provider("SPEEDSMS")
                    .mode("LIVE")
                    .status("SENT")
                    .messageId(tranId)
                    .detail("SpeedSMS.vn đã tiếp nhận tin nhắn OTP.")
                    .dispatchedAt(Instant.now())
                    .build();
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Lỗi gửi SMS OTP qua SpeedSMS: {}", ex.getMessage());
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Không thể gửi SMS OTP qua cổng SpeedSMS.vn");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
