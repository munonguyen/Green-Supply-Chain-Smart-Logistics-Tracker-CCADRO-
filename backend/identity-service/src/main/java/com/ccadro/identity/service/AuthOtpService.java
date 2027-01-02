package com.ccadro.identity.service;

import com.ccadro.identity.configuration.OtpProperties;
import com.ccadro.identity.dto.request.AccountOtpSendRequest;
import com.ccadro.identity.dto.request.AccountOtpVerifyRequest;
import com.ccadro.identity.dto.request.ForgotPasswordResetRequest;
import com.ccadro.identity.dto.request.SendOtpRequest;
import com.ccadro.identity.dto.request.VerifyOtpRequest;
import com.ccadro.identity.dto.response.AccountVerificationStatusResponse;
import com.ccadro.identity.dto.response.OtpSendResponse;
import com.ccadro.identity.dto.response.OtpVerifyResponse;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.repository.HubAuthAuditLogRepository;
import com.ccadro.identity.repository.HubIamAccountRepository;
import com.ccadro.identity.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Manages Email (Brevo) & Phone SMS (eSMS/SpeedSMS) OTP challenges using:
 * <ul>
 *   <li>Redis ephemeral storage with TTL (no SQL OTP table, no OTP blacklist)</li>
 *   <li>HMAC-SHA256 keyed by server secret (never stores plaintext OTP)</li>
 *   <li>CSPRNG ({@link SecureRandom}) 6-digit code generation</li>
 *   <li>Purpose binding ({@code REGISTER}, {@code FORGOT_PASSWORD}, {@code VERIFY_EMAIL}, {@code VERIFY_PHONE})</li>
 *   <li>Atomic Lua verification + delete-on-use + lockout invalidation</li>
 *   <li>Resend cooldown + hourly send rate-limit + 15-min verify rate-limit</li>
 *   <li>Never logs plaintext OTP codes</li>
 * </ul>
 */
@Service
@Slf4j
public class AuthOtpService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^(0|84)(3|5|7|8|9)\\d{8}$");
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final RedisOtpStore otpStore;
    private final UserRepository userRepository;
    private final HubIamAccountRepository hubIamAccountRepository;
    private final HubAuthAuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpProperties otpProperties;
    private final RestClient restClient;
    private final String internalToken;
    private final byte[] hmacKeyBytes;

    @Autowired
    public AuthOtpService(
            RedisOtpStore otpStore,
            UserRepository userRepository,
            HubIamAccountRepository hubIamAccountRepository,
            HubAuthAuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            OtpProperties otpProperties,
            RestClient.Builder restClientBuilder,
            @Value("${ccadro.internal-token:}") String internalToken) {
        this.otpStore = otpStore;
        this.userRepository = userRepository;
        this.hubIamAccountRepository = hubIamAccountRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpProperties = otpProperties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        // eOTP recommends >= 35s read timeout for synchronous multi-channel fallback.
        factory.setReadTimeout(35000);
        this.restClient = restClientBuilder
                .baseUrl(otpProperties.getNotificationServiceUrl())
                .requestFactory(factory)
                .build();
        this.internalToken = internalToken != null ? internalToken : "";
        this.hmacKeyBytes = initHmacKey(otpProperties.getHmacSecret());
    }

    AuthOtpService(
            RedisOtpStore otpStore,
            UserRepository userRepository,
            HubIamAccountRepository hubIamAccountRepository,
            HubAuthAuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            OtpProperties otpProperties,
            RestClient restClient,
            String internalToken) {
        this.otpStore = otpStore;
        this.userRepository = userRepository;
        this.hubIamAccountRepository = hubIamAccountRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpProperties = otpProperties;
        this.restClient = restClient;
        this.internalToken = internalToken != null ? internalToken : "";
        this.hmacKeyBytes = initHmacKey(otpProperties.getHmacSecret());
    }

    public boolean isRequireOnRegister() {
        return otpProperties.isRequireOnRegister();
    }

    public OtpSendResponse sendPublicOtp(SendOtpRequest request) {
        String channel = normalizeChannel(request.getChannel());
        String purpose = request.getPurpose().trim().toUpperCase(Locale.ROOT);
        if (!"REGISTER".equals(purpose) && !"FORGOT_PASSWORD".equals(purpose)) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Mục đích OTP không hợp lệ");
        }
        String target = normalizeTarget(channel, request.getTarget());
        String boundUsername = null;
        String recipientName = null;

        if ("REGISTER".equals(purpose)) {
            if ("EMAIL".equals(channel) && userRepository.existsByEmail(target)) {
                throw new AppException(ErrorCode.USER_EXISTED, "Email này đã được đăng ký tài khoản.");
            }
            if ("SMS".equals(channel) && findUserByPhone(target).isPresent()) {
                throw new AppException(ErrorCode.USER_EXISTED, "Số điện thoại này đã được liên kết với tài khoản khác.");
            }
        } else {
            Optional<User> existing = "EMAIL".equals(channel)
                    ? userRepository.findByEmailIgnoreCase(target)
                    : findUserByPhone(target);
            if (existing.isEmpty() || Boolean.TRUE.equals(existing.get().getIsDeleted())) {
                throw new AppException(
                        ErrorCode.USER_NOT_EXISTED,
                        "EMAIL".equals(channel)
                                ? "Không tìm thấy tài khoản nào gắn với email này."
                                : "Không tìm thấy tài khoản nào gắn với số điện thoại này.");
            }
            boundUsername = existing.get().getUsername();
            recipientName = fullNameOf(existing.get());
        }

        return issueAndDispatchChallenge(channel, target, purpose, boundUsername, recipientName);
    }

    public OtpVerifyResponse verifyPublicOtp(VerifyOtpRequest request) {
        String channel = normalizeChannel(request.getChannel());
        String purpose = request.getPurpose().trim().toUpperCase(Locale.ROOT);
        if (!"REGISTER".equals(purpose) && !"FORGOT_PASSWORD".equals(purpose)) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Mục đích OTP không hợp lệ");
        }
        String target = normalizeTarget(channel, request.getTarget());

        otpStore.enforceVerifyRateLimit(channel, target, otpProperties.getMaxVerifyPer15Min());

        String otpKey = resolveOtpKeyForVerify(request.getChallengeId(), purpose, channel, target);
        RedisOtpStore.ChallengeMetadata meta = otpStore.peekChallengeContext(otpKey)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        if (request.getChallengeId() != null && !request.getChallengeId().toString().equals(meta.challengeId())) {
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
        }
        if (!purpose.equals(meta.purpose()) || !channel.equals(meta.channel()) || !target.equals(meta.target())) {
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
        }

        RedisOtpStore.VerifyResult result;
        if (meta.isExternalManaged() || notBlank(request.getPopupResult())) {
            result = verifyViaNotificationService(otpKey, meta, request.getOtpCode(), request.getPopupResult(), target);
        } else {
            requireSixDigitOtp(request.getOtpCode());
            String computedHash = computeOtpHmac(meta.challengeId(), purpose, channel, target, request.getOtpCode());
            result = otpStore.verifyAndDeleteOtp(
                    otpKey, meta.challengeId(), purpose, channel, target, "", computedHash);
        }

        handleVerifyFailureIfNeeded(result);

        String verificationToken = randomHex(32);
        VerifiedOtpContext context = new VerifiedOtpContext(channel, target, purpose, result.username());
        otpStore.storeVerificationToken(
                verificationToken,
                context,
                Duration.ofSeconds(Math.max(1, otpProperties.getVerificationTokenTtlSeconds())));

        return OtpVerifyResponse.builder()
                .verified(true)
                .channel(channel)
                .maskedTarget(maskTarget(channel, target))
                .purpose(purpose)
                .verificationToken(verificationToken)
                .expiresInSeconds(otpProperties.getVerificationTokenTtlSeconds())
                .build();
    }

    public VerifiedOtpContext consumeVerifiedToken(
            String verificationToken, String expectedPurpose, String expectedEmail, String expectedPhone) {
        if (verificationToken == null || verificationToken.isBlank()) {
            throw new AppException(ErrorCode.OTP_VERIFICATION_REQUIRED);
        }
        VerifiedOtpContext context = otpStore.consumeVerificationToken(verificationToken.trim())
                .orElseThrow(() -> new AppException(
                        ErrorCode.OTP_INVALID_OR_EXPIRED,
                        "Mã xác thực OTP đã được sử dụng, không hợp lệ hoặc đã hết hạn."));

        if (!expectedPurpose.equals(context.purpose())) {
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED, "Mã xác thực OTP không khớp mục đích yêu cầu.");
        }

        if ("REGISTER".equals(expectedPurpose)) {
            if ("EMAIL".equals(context.channel())) {
                String cleanEmail = normalizeEmail(expectedEmail);
                if (!cleanEmail.equals(context.target())) {
                    throw new AppException(
                            ErrorCode.OTP_INVALID_OR_EXPIRED,
                            "Email đăng ký không khớp với email đã xác thực OTP.");
                }
            } else {
                String cleanPhone = normalizeVietnamPhone(expectedPhone);
                if (!cleanPhone.equals(context.target())) {
                    throw new AppException(
                            ErrorCode.OTP_INVALID_OR_EXPIRED,
                            "Số điện thoại đăng ký không khớp với số đã xác thực OTP.");
                }
            }
        }

        return context;
    }

    @Transactional
    public void resetPasswordWithOtp(
            ForgotPasswordResetRequest request, AuthenticationService authenticationService) {
        String newPassword = request.getNewPassword() != null ? request.getNewPassword().trim() : "";
        if (newPassword.length() < 3) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Mật khẩu mới tối thiểu 3 ký tự");
        }
        VerifiedOtpContext consumed = consumeVerifiedToken(
                request.getVerificationToken(), "FORGOT_PASSWORD", null, null);
        String username = consumed.username();
        if (username == null || username.isBlank()) {
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
        }
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        String encoded = passwordEncoder.encode(newPassword);
        Instant now = Instant.now();
        user.setPassword(encoded);
        user.setPasswordChangedAt(now);
        user.setMustChangePassword(false);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(now);
        userRepository.save(user);

        hubIamAccountRepository.findByUsernameIgnoreCase(username).ifPresent(acc -> {
            acc.setPasswordHash(encoded);
            acc.setUpdatedAt(now);
            hubIamAccountRepository.save(acc);
        });

        authenticationService.revokeAllSessionsForUser(username, "PASSWORD_RESET_OTP");
        writeAudit(username, consumed.channel(), "PASSWORD_RESET_OTP", 200,
                "Đặt lại mật khẩu thành công qua OTP " + consumed.channel());
    }

    public AccountVerificationStatusResponse getAccountVerificationStatus(String username) {
        User user = userRepository.findByUsername(requireUsername(username))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        return AccountVerificationStatusResponse.builder()
                .email(user.getEmail())
                .emailVerified(user.isEmailVerified())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .phoneNumber(user.getPhoneNumber())
                .phoneVerified(user.isPhoneVerified())
                .phoneVerifiedAt(user.getPhoneVerifiedAt())
                .build();
    }

    public OtpSendResponse sendAccountVerificationOtp(String username, AccountOtpSendRequest request) {
        String cleanUsername = requireUsername(username);
        User user = userRepository.findByUsername(cleanUsername)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        String channel = normalizeChannel(request.getChannel());
        String rawTarget = (request.getTarget() != null && !request.getTarget().isBlank())
                ? request.getTarget()
                : ("EMAIL".equals(channel) ? user.getEmail() : user.getPhoneNumber());
        String target = normalizeTarget(channel, rawTarget);
        String purpose = "EMAIL".equals(channel) ? "VERIFY_EMAIL" : "VERIFY_PHONE";

        if ("EMAIL".equals(channel)) {
            Optional<User> owner = userRepository.findByEmailIgnoreCase(target);
            if (owner.isPresent() && !owner.get().getId().equals(user.getId())) {
                throw new AppException(ErrorCode.USER_EXISTED, "Email này đang được sử dụng bởi tài khoản khác.");
            }
        } else {
            Optional<User> owner = findUserByPhone(target);
            if (owner.isPresent() && !owner.get().getId().equals(user.getId())) {
                throw new AppException(ErrorCode.USER_EXISTED, "Số điện thoại này đang được sử dụng bởi tài khoản khác.");
            }
        }

        return issueAndDispatchChallenge(channel, target, purpose, cleanUsername, fullNameOf(user));
    }

    @Transactional
    public AccountVerificationStatusResponse verifyAccountContactOtp(
            String username, AccountOtpVerifyRequest request) {
        String cleanUsername = requireUsername(username);
        User user = userRepository.findByUsername(cleanUsername)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        String otpKey = otpStore.resolveKeyByChallengeId(request.getChallengeId())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        RedisOtpStore.ChallengeMetadata meta = otpStore.peekChallengeContext(otpKey)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));

        if (!cleanUsername.equals(meta.username())
                || (!"VERIFY_EMAIL".equals(meta.purpose()) && !"VERIFY_PHONE".equals(meta.purpose()))) {
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
        }

        otpStore.enforceVerifyRateLimit(meta.channel(), meta.target(), otpProperties.getMaxVerifyPer15Min());

        RedisOtpStore.VerifyResult result;
        if (meta.isExternalManaged() || notBlank(request.getPopupResult())) {
            result = verifyViaNotificationService(otpKey, meta, request.getOtpCode(), request.getPopupResult(), meta.target());
        } else {
            requireSixDigitOtp(request.getOtpCode());
            String computedHash = computeOtpHmac(
                    meta.challengeId(), meta.purpose(), meta.channel(), meta.target(), request.getOtpCode());
            result = otpStore.verifyAndDeleteOtp(
                    otpKey, meta.challengeId(), meta.purpose(), meta.channel(), meta.target(), cleanUsername, computedHash);
        }

        handleVerifyFailureIfNeeded(result);

        Instant now = Instant.now();
        if ("EMAIL".equals(meta.channel())) {
            user.setEmail(meta.target());
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(now);
        } else {
            user.setPhoneNumber(meta.target());
            user.setPhoneVerified(true);
            user.setPhoneVerifiedAt(now);
        }
        user.setUpdatedAt(now);
        userRepository.save(user);

        writeAudit(cleanUsername, meta.channel(), "CONTACT_VERIFIED_OTP", 200,
                "Xác minh " + meta.channel() + " thành công qua OTP");

        return AccountVerificationStatusResponse.builder()
                .email(user.getEmail())
                .emailVerified(user.isEmailVerified())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .phoneNumber(user.getPhoneNumber())
                .phoneVerified(user.isPhoneVerified())
                .phoneVerifiedAt(user.getPhoneVerifiedAt())
                .build();
    }

    private OtpSendResponse issueAndDispatchChallenge(
            String channel, String target, String purpose, String username, String recipientName) {
        otpStore.enforceSendRateLimit(channel, target, purpose, otpProperties.getMaxSendsPerHour());

        String otpCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        UUID challengeId = UUID.randomUUID();
        String otpHash = computeOtpHmac(challengeId.toString(), purpose, channel, target, otpCode);

        DispatchOutcome dispatch = dispatchViaNotificationService(
                channel, target, otpCode, purpose, recipientName, challengeId.toString());

        if (dispatch.externalManaged()) {
            otpStore.storeOtp(
                    challengeId.toString(),
                    purpose,
                    channel,
                    target,
                    username,
                    "",
                    otpProperties.getMaxAttempts(),
                    Duration.ofSeconds(Math.max(1, otpProperties.getTtlSeconds())),
                    dispatch.provider(),
                    dispatch.messageId());
        } else {
            otpStore.storeOtp(
                    challengeId.toString(),
                    purpose,
                    channel,
                    target,
                    username,
                    otpHash,
                    otpProperties.getMaxAttempts(),
                    Duration.ofSeconds(Math.max(1, otpProperties.getTtlSeconds())));
        }

        otpStore.recordSendRateLimit(channel, target, purpose, otpProperties.getCooldownSeconds());

        String sandboxCode = null;
        if ("SANDBOX".equalsIgnoreCase(dispatch.mode()) && otpProperties.isExposeSandboxCode()) {
            sandboxCode = dispatch.externalManaged() ? dispatch.sandboxCode() : otpCode;
        }

        return OtpSendResponse.builder()
                .challengeId(challengeId)
                .channel(channel)
                .maskedTarget(maskTarget(channel, target))
                .purpose(purpose)
                .expiresInSeconds(otpProperties.getTtlSeconds())
                .cooldownSeconds(otpProperties.getCooldownSeconds())
                .deliveryMode(dispatch.mode())
                .deliveryProvider(dispatch.provider())
                .sandboxOtpCode(sandboxCode)
                .popupSession(dispatch.popupSession())
                .build();
    }

    private String resolveOtpKeyForVerify(UUID challengeId, String purpose, String channel, String target) {
        if (challengeId != null) {
            return otpStore.resolveKeyByChallengeId(challengeId)
                    .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED));
        }
        return RedisOtpStore.otpKey(purpose, channel, target);
    }

    private void handleVerifyFailureIfNeeded(RedisOtpStore.VerifyResult result) {
        switch (result.status()) {
            case OK -> {
                // Valid OTP already atomically deleted from Redis.
            }
            case LOCKED -> throw new AppException(ErrorCode.OTP_LOCKED);
            case INVALID -> throw new AppException(
                    ErrorCode.OTP_INVALID_OR_EXPIRED,
                    "Mã OTP không chính xác. Bạn còn " + result.remainingAttempts() + " lần thử.");
            case MISMATCH, NOT_FOUND -> throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED);
        }
    }

    String computeOtpHmac(String challengeId, String purpose, String channel, String target, String otpCode) {
        String payload = challengeId + ":" + purpose + ":" + channel + ":" + target + ":" + otpCode.trim();
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hmacKeyBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    private DispatchOutcome dispatchViaNotificationService(
            String channel, String target, String otpCode, String purpose, String recipientName, String referenceCode) {
        String defaultProvider = "EMAIL".equals(channel) ? "BREVO_TRANSACTIONAL_API" : "ESMS";
        if (internalToken.isBlank()) {
            log.info("[OTP LOCAL SANDBOX] channel={} purpose={} ref={} (CCADRO_INTERNAL_TOKEN not set)",
                    channel, purpose, referenceCode);
            return new DispatchOutcome(defaultProvider, "SANDBOX", "local-sandbox-" + referenceCode.substring(0, 8), false, null, null);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", channel);
        payload.put("target", target);
        payload.put("otpCode", otpCode);
        payload.put("purpose", purpose);
        payload.put("recipientName", recipientName != null ? recipientName : "");
        payload.put("ttlMinutes", Math.max(1, otpProperties.getTtlSeconds() / 60));
        payload.put("referenceCode", referenceCode);

        try {
            Map<String, Object> body = restClient.post()
                    .uri("/internal/otp/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Internal-Token", internalToken)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String provider = body != null && body.get("provider") != null
                    ? String.valueOf(body.get("provider"))
                    : defaultProvider;
            String mode = body != null && body.get("mode") != null
                    ? String.valueOf(body.get("mode"))
                    : "SANDBOX";
            String messageId = body != null && body.get("messageId") != null
                    ? String.valueOf(body.get("messageId"))
                    : "";
            boolean externalManaged = body != null && Boolean.TRUE.equals(body.get("externalManaged"));
            String remoteSandboxCode = body != null && body.get("sandboxCode") != null
                    ? String.valueOf(body.get("sandboxCode"))
                    : null;
            String popupSession = body != null && body.get("popupSession") != null
                    ? String.valueOf(body.get("popupSession"))
                    : null;
            return new DispatchOutcome(provider, mode, messageId, externalManaged, remoteSandboxCode, popupSession);
        } catch (Exception ex) {
            log.warn("notification-service /internal/otp/send unavailable ({}); using local SANDBOX fallback",
                    ex.getMessage());
            return new DispatchOutcome(defaultProvider, "SANDBOX", "fallback-sandbox-" + referenceCode.substring(0, 8), false, null, null);
        }
    }

    private RedisOtpStore.VerifyResult verifyViaNotificationService(
            String otpKey, RedisOtpStore.ChallengeMetadata meta, String rawOtpCode, String popupResult, String phone) {
        String cleanPopup = popupResult != null ? popupResult.trim() : "";
        if (cleanPopup.isBlank()) {
            requireSixDigitOtp(rawOtpCode);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("provider", meta.externalProvider());
        payload.put("requestId", meta.externalRequestId());
        if (!cleanPopup.isBlank()) {
            payload.put("popupResult", cleanPopup);
        } else {
            payload.put("otpCode", rawOtpCode.trim());
        }
        payload.put("phone", phone);

        try {
            Map<String, Object> body = restClient.post()
                    .uri("/internal/otp/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Internal-Token", internalToken)
                    .body(payload)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String statusRaw = body != null && body.get("status") != null
                    ? String.valueOf(body.get("status")).toUpperCase(Locale.ROOT)
                    : "NOT_FOUND";
            int remaining = 0;
            if (body != null && body.get("remainingAttempts") != null) {
                try {
                    remaining = Integer.parseInt(String.valueOf(body.get("remainingAttempts")).trim());
                } catch (NumberFormatException ignored) {
                    remaining = 0;
                }
            }
            return switch (statusRaw) {
                case "OK" -> {
                    otpStore.deleteOtp(otpKey, meta.challengeId());
                    yield new RedisOtpStore.VerifyResult(RedisOtpStore.VerifyStatus.OK, 0, meta.username());
                }
                case "LOCKED" -> {
                    otpStore.deleteOtp(otpKey, meta.challengeId());
                    yield new RedisOtpStore.VerifyResult(RedisOtpStore.VerifyStatus.LOCKED, 0, null);
                }
                case "INVALID" -> new RedisOtpStore.VerifyResult(
                        RedisOtpStore.VerifyStatus.INVALID, remaining, null);
                default -> {
                    otpStore.deleteOtp(otpKey, meta.challengeId());
                    yield new RedisOtpStore.VerifyResult(RedisOtpStore.VerifyStatus.NOT_FOUND, 0, null);
                }
            };
        } catch (Exception ex) {
            log.warn("notification-service /internal/otp/verify unavailable: {}", ex.getMessage());
            throw new AppException(ErrorCode.OTP_INVALID_OR_EXPIRED, "Không thể xác minh OTP lúc này. Vui lòng thử lại.");
        }
    }

    private Optional<User> findUserByPhone(String normalizedPhone) {
        Optional<User> direct = userRepository.findFirstByPhoneNumber(normalizedPhone);
        if (direct.isPresent()) {
            return direct;
        }
        String intl = normalizedPhone.startsWith("0") ? "84" + normalizedPhone.substring(1) : normalizedPhone;
        Optional<User> withIntl = userRepository.findFirstByPhoneNumber(intl);
        if (withIntl.isPresent()) {
            return withIntl;
        }
        return userRepository.findFirstByPhoneNumber("+" + intl);
    }

    private String normalizeChannel(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Kênh gửi OTP không được để trống");
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!"EMAIL".equals(upper) && !"SMS".equals(upper)) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Kênh gửi OTP chỉ hỗ trợ EMAIL hoặc SMS");
        }
        return upper;
    }

    private String normalizeTarget(String channel, String raw) {
        return "EMAIL".equals(channel) ? normalizeEmail(raw) : normalizeVietnamPhone(raw);
    }

    private String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Email không được để trống");
        }
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        if (!isValidEmail(clean)) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Email không đúng định dạng");
        }
        return clean;
    }

    private static boolean isValidEmail(String email) {
        if (email == null || email.isEmpty() || email.length() > 254) {
            return false;
        }
        for (int i = 0; i < email.length(); i++) {
            if (Character.isWhitespace(email.charAt(i))) {
                return false;
            }
        }
        int at = email.indexOf('@');
        if (at <= 0 || at != email.lastIndexOf('@') || at >= email.length() - 1) {
            return false;
        }
        String domain = email.substring(at + 1);
        return domain.indexOf('.') > 0
                && !domain.startsWith(".")
                && !domain.endsWith(".")
                && !domain.contains("..");
    }

    public String normalizeVietnamPhone(String raw) {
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
        return digits.startsWith("84") ? "0" + digits.substring(2) : digits;
    }

    private String maskTarget(String channel, String target) {
        if ("SMS".equals(channel)) {
            if (target.length() <= 6) {
                return "***";
            }
            return target.substring(0, 3) + "****" + target.substring(target.length() - 3);
        }
        int at = target.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? target.substring(at) : "");
        }
        return target.charAt(0) + "***" + target.substring(at - 1);
    }

    private String fullNameOf(User user) {
        String combined = ((user.getLastName() != null ? user.getLastName() : "")
                + " "
                + (user.getFirstName() != null ? user.getFirstName() : "")).trim();
        return combined.isBlank() ? user.getUsername() : combined;
    }

    private String requireUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return username.trim();
    }

    private void writeAudit(String username, String channel, String eventType, int httpStatus, String detail) {
        try {
            auditLogRepository.save(HubAuthAuditLog.builder()
                    .username(username)
                    .functionalRole(channel)
                    .eventType(eventType)
                    .httpStatus(httpStatus)
                    .detail(detail)
                    .build());
        } catch (Exception ex) {
            log.debug("Failed to write OTP audit log: {}", ex.getMessage());
        }
    }

    private static byte[] initHmacKey(String configuredSecret) {
        if (configuredSecret != null && !configuredSecret.isBlank()) {
            return configuredSecret.trim().getBytes(StandardCharsets.UTF_8);
        }
        log.warn("CCADRO_OTP_HMAC_SECRET is blank; generating ephemeral CSPRNG HMAC key for OTP hashing.");
        byte[] key = new byte[32];
        SECURE_RANDOM.nextBytes(key);
        return key;
    }

    private static String randomHex(int byteCount) {
        byte[] bytes = new byte[byteCount];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static void requireSixDigitOtp(String rawOtpCode) {
        if (rawOtpCode == null || !rawOtpCode.trim().matches("^\\d{6}$")) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Mã OTP phải gồm đúng 6 chữ số");
        }
    }

    private record DispatchOutcome(
            String provider,
            String mode,
            String messageId,
            boolean externalManaged,
            String sandboxCode,
            String popupSession) {}
}
