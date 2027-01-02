package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ccadro.identity.configuration.OtpProperties;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import com.ccadro.identity.dto.request.AccountOtpSendRequest;
import com.ccadro.identity.dto.request.AccountOtpVerifyRequest;
import com.ccadro.identity.dto.request.ForgotPasswordResetRequest;
import com.ccadro.identity.dto.request.SendOtpRequest;
import com.ccadro.identity.dto.request.VerifyOtpRequest;
import com.ccadro.identity.dto.response.AccountVerificationStatusResponse;
import com.ccadro.identity.dto.response.OtpSendResponse;
import com.ccadro.identity.dto.response.OtpVerifyResponse;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.repository.HubAuthAuditLogRepository;
import com.ccadro.identity.repository.HubIamAccountRepository;
import com.ccadro.identity.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.RestClient;

class AuthOtpServiceTest {
    private RedisOtpStore otpStore;
    private UserRepository userRepository;
    private HubIamAccountRepository hubIamAccountRepository;
    private HubAuthAuditLogRepository auditLogRepository;
    private PasswordEncoder passwordEncoder;
    private OtpProperties otpProperties;
    private AuthOtpService service;

    @BeforeEach
    void setUp() {
        otpStore = new RedisOtpStore(null, new ObjectMapper());
        userRepository = mock(UserRepository.class);
        hubIamAccountRepository = mock(HubIamAccountRepository.class);
        auditLogRepository = mock(HubAuthAuditLogRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        otpProperties = new OtpProperties();
        otpProperties.setHmacSecret("unit-test-hmac-secret-key-ccadro-otp");
        otpProperties.setMaxAttempts(3);
        otpProperties.setCooldownSeconds(60);
        otpProperties.setMaxSendsPerHour(10);
        otpProperties.setMaxVerifyPer15Min(15);
        otpProperties.setExposeSandboxCode(true);

        service = new AuthOtpService(
                otpStore,
                userRepository,
                hubIamAccountRepository,
                auditLogRepository,
                passwordEncoder,
                otpProperties,
                RestClient.builder().build(),
                "");
    }

    @Test
    void registerEmailOtpSendVerifyDeletesImmediatelyAndConsumesOnce() {
        when(userRepository.existsByEmail("new@logivern.online")).thenReturn(false);

        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("NEW@Logivern.Online")
                .purpose("REGISTER")
                .build());
        assertEquals("SANDBOX", sent.getDeliveryMode());
        assertNotNull(sent.getSandboxOtpCode());
        assertTrue(sent.getSandboxOtpCode().matches("\\d{6}"));
        assertEquals("n***w@logivern.online", sent.getMaskedTarget());

        // Wrong OTP fails with remaining attempts
        AppException wrongEx = assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("EMAIL")
                .target("new@logivern.online")
                .purpose("REGISTER")
                .otpCode("000000".equals(sent.getSandboxOtpCode()) ? "111111" : "000000")
                .build()));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, wrongEx.getErrorCode());

        // Correct OTP returns single-use verification token and deletes OTP from Redis immediately
        OtpVerifyResponse verified = service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("EMAIL")
                .target("new@logivern.online")
                .purpose("REGISTER")
                .otpCode(sent.getSandboxOtpCode())
                .build());
        assertTrue(verified.isVerified());
        assertNotNull(verified.getVerificationToken());

        // Re-verifying the same OTP immediately fails because it was deleted on use (no blacklist needed)
        AppException replayEx = assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("EMAIL")
                .target("new@logivern.online")
                .purpose("REGISTER")
                .otpCode(sent.getSandboxOtpCode())
                .build()));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, replayEx.getErrorCode());

        // Consume once succeeds
        VerifiedOtpContext consumed = service.consumeVerifiedToken(
                verified.getVerificationToken(), "REGISTER", "new@logivern.online", null);
        assertEquals("EMAIL", consumed.channel());
        assertEquals("new@logivern.online", consumed.target());
        assertEquals("REGISTER", consumed.purpose());

        // Re-consuming fails
        assertThrows(AppException.class, () -> service.consumeVerifiedToken(
                verified.getVerificationToken(), "REGISTER", "new@logivern.online", null));
    }

    @Test
    void enforcesPurposeBindingOnOtpAndVerificationToken() {
        when(userRepository.existsByEmail("bind@logivern.online")).thenReturn(false);
        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("bind@logivern.online")
                .purpose("REGISTER")
                .build());

        // Using REGISTER OTP on FORGOT_PASSWORD must fail
        AppException wrongPurposeVerify = assertThrows(AppException.class, () -> service.verifyPublicOtp(
                VerifyOtpRequest.builder()
                        .challengeId(sent.getChallengeId())
                        .channel("EMAIL")
                        .target("bind@logivern.online")
                        .purpose("FORGOT_PASSWORD")
                        .otpCode(sent.getSandboxOtpCode())
                        .build()));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, wrongPurposeVerify.getErrorCode());

        // Valid REGISTER verify succeeds
        OtpVerifyResponse verified = service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("EMAIL")
                .target("bind@logivern.online")
                .purpose("REGISTER")
                .otpCode(sent.getSandboxOtpCode())
                .build());

        // Using REGISTER verification token for FORGOT_PASSWORD must fail
        AppException wrongPurposeConsume = assertThrows(AppException.class, () -> service.consumeVerifiedToken(
                verified.getVerificationToken(), "FORGOT_PASSWORD", null, null));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, wrongPurposeConsume.getErrorCode());
    }

    @Test
    void resendOverwritesOldOtpAndInvalidatesPreviousChallengeId() {
        when(userRepository.existsByEmail("resend@logivern.online")).thenReturn(false);
        otpProperties.setCooldownSeconds(0);
        // Directly seed first OTP and verify overwrite via service (use cooldown=0 in store)
        String firstCode = "123456";
        UUID firstId = UUID.randomUUID();
        String firstHash = service.computeOtpHmac(firstId.toString(), "REGISTER", "EMAIL", "resend@logivern.online", firstCode);
        otpStore.storeOtp(firstId.toString(), "REGISTER", "EMAIL", "resend@logivern.online", null,
                firstHash, 5, java.time.Duration.ofMinutes(5));

        OtpSendResponse second = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("resend@logivern.online")
                .purpose("REGISTER")
                .build());

        // Old challengeId is invalidated immediately
        assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(firstId)
                .channel("EMAIL")
                .target("resend@logivern.online")
                .purpose("REGISTER")
                .otpCode(firstCode)
                .build()));

        // New OTP works
        OtpVerifyResponse verified = service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(second.getChallengeId())
                .channel("EMAIL")
                .target("resend@logivern.online")
                .purpose("REGISTER")
                .otpCode(second.getSandboxOtpCode())
                .build());
        assertTrue(verified.isVerified());
    }

    @Test
    void locksAndDeletesChallengeAfterMaxFailedAttempts() {
        when(userRepository.existsByEmail("lock@logivern.online")).thenReturn(false);
        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("lock@logivern.online")
                .purpose("REGISTER")
                .build());
        String wrongCode = "000000".equals(sent.getSandboxOtpCode()) ? "999999" : "000000";

        assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("lock@logivern.online")
                .purpose("REGISTER").otpCode(wrongCode).build()));
        assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("lock@logivern.online")
                .purpose("REGISTER").otpCode(wrongCode).build()));
        AppException lockEx = assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("lock@logivern.online")
                .purpose("REGISTER").otpCode(wrongCode).build()));
        assertEquals(ErrorCode.OTP_LOCKED, lockEx.getErrorCode());

        // Even the real code fails because the locked OTP was deleted from Redis
        AppException afterLockEx = assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("lock@logivern.online")
                .purpose("REGISTER").otpCode(sent.getSandboxOtpCode()).build()));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, afterLockEx.getErrorCode());
    }

    @Test
    void concurrentAtomicVerificationAllowsOnlyOneSuccess() {
        when(userRepository.existsByEmail("race@logivern.online")).thenReturn(false);
        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("race@logivern.online")
                .purpose("REGISTER")
                .build());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();

        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    service.verifyPublicOtp(VerifyOtpRequest.builder()
                            .challengeId(sent.getChallengeId())
                            .channel("EMAIL")
                            .target("race@logivern.online")
                            .purpose("REGISTER")
                            .otpCode(sent.getSandboxOtpCode())
                            .build());
                    successes.incrementAndGet();
                } catch (AppException ex) {
                    if (ex.getErrorCode() == ErrorCode.OTP_INVALID_OR_EXPIRED) {
                        failures.incrementAndGet();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        try {
            ready.await();
            start.countDown();
            done.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
    }

    @Test
    void forgotPasswordSmsFlowResetsPasswordAndRevokesSessions() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("alice")
                .email("alice@logivern.online")
                .phoneNumber("0901234567")
                .password(passwordEncoder.encode("oldPass"))
                .isDeleted(false)
                .build();
        when(userRepository.findFirstByPhoneNumber("0901234567")).thenReturn(Optional.of(user));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(hubIamAccountRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.empty());

        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("SMS")
                .target("+84 901 234 567")
                .purpose("FORGOT_PASSWORD")
                .build());
        assertEquals("090****567", sent.getMaskedTarget());

        OtpVerifyResponse verified = service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("SMS")
                .target("0901234567")
                .purpose("FORGOT_PASSWORD")
                .otpCode(sent.getSandboxOtpCode())
                .build());

        AuthenticationService authService = mock(AuthenticationService.class);
        service.resetPasswordWithOtp(ForgotPasswordResetRequest.builder()
                .verificationToken(verified.getVerificationToken())
                .newPassword("newSecret123")
                .build(), authService);

        assertTrue(passwordEncoder.matches("newSecret123", user.getPassword()));
        verify(authService).revokeAllSessionsForUser("alice", "PASSWORD_RESET_OTP");
    }

    @Test
    void accountVerificationMarksPhoneVerifiedAndEnforcesCooldown() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("bob")
                .email("bob@logivern.online")
                .phoneNumber("0987654321")
                .emailVerified(false)
                .phoneVerified(false)
                .build();
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(user));
        when(userRepository.findFirstByPhoneNumber("0987654321")).thenReturn(Optional.of(user));

        OtpSendResponse sent = service.sendAccountVerificationOtp("bob", AccountOtpSendRequest.builder()
                .channel("SMS")
                .target("0987654321")
                .build());
        AccountVerificationStatusResponse status = service.verifyAccountContactOtp("bob", AccountOtpVerifyRequest.builder()
                .challengeId(sent.getChallengeId())
                .otpCode(sent.getSandboxOtpCode())
                .build());
        assertTrue(status.isPhoneVerified());
        assertNotNull(status.getPhoneVerifiedAt());
        assertFalse(status.isEmailVerified());

        // Ensure cooldown is enforced immediately on resend
        AppException cooldown = assertThrows(AppException.class, () ->
                service.sendAccountVerificationOtp("bob", AccountOtpSendRequest.builder()
                        .channel("SMS").target("0987654321").build()));
        assertEquals(ErrorCode.OTP_COOLDOWN_ACTIVE, cooldown.getErrorCode());
    }

    @Test
    void enforcesVerifyRateLimitWithin15Minutes() {
        otpProperties.setMaxVerifyPer15Min(2);
        when(userRepository.existsByEmail("rl@logivern.online")).thenReturn(false);
        OtpSendResponse sent = service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("rl@logivern.online")
                .purpose("REGISTER")
                .build());
        String wrongCode = "000000".equals(sent.getSandboxOtpCode()) ? "111111" : "000000";

        assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("rl@logivern.online")
                .purpose("REGISTER").otpCode(wrongCode).build()));
        assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("rl@logivern.online")
                .purpose("REGISTER").otpCode(wrongCode).build()));
        AppException rateLimited = assertThrows(AppException.class, () -> service.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId()).channel("EMAIL").target("rl@logivern.online")
                .purpose("REGISTER").otpCode(sent.getSandboxOtpCode()).build()));
        assertEquals(ErrorCode.OTP_RATE_LIMITED, rateLimited.getErrorCode());
    }

    @Test
    void hmacDependsOnPurposeAndChallengeId() {
        String h1 = service.computeOtpHmac("id-1", "REGISTER", "EMAIL", "a@b.com", "123456");
        String h2 = service.computeOtpHmac("id-1", "FORGOT_PASSWORD", "EMAIL", "a@b.com", "123456");
        String h3 = service.computeOtpHmac("id-2", "REGISTER", "EMAIL", "a@b.com", "123456");
        assertEquals(64, h1.length());
        assertNotEquals(h1, h2);
        assertNotEquals(h1, h3);
    }

    @Test
    void externallyManagedEotpSendVerifyAndSingleUseDeletion() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8087");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://localhost:8087/internal/otp/send"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"channel\":\"SMS\",\"provider\":\"EOTP\",\"mode\":\"SANDBOX\",\"status\":\"SANDBOX_SENT\",\"messageId\":\"eotp-req-1\",\"externalManaged\":true,\"sandboxCode\":\"654321\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:8087/internal/otp/verify"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"verified\":false,\"status\":\"INVALID\",\"remainingAttempts\":4}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:8087/internal/otp/verify"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"verified\":true,\"status\":\"OK\",\"remainingAttempts\":0}",
                        MediaType.APPLICATION_JSON));

        AuthOtpService eotpService = new AuthOtpService(
                otpStore,
                userRepository,
                hubIamAccountRepository,
                auditLogRepository,
                passwordEncoder,
                otpProperties,
                builder.build(),
                "internal-test-token");

        when(userRepository.findFirstByPhoneNumber("0905556666")).thenReturn(Optional.empty());
        OtpSendResponse sent = eotpService.sendPublicOtp(SendOtpRequest.builder()
                .channel("SMS")
                .target("0905556666")
                .purpose("REGISTER")
                .build());
        assertEquals("EOTP", sent.getDeliveryProvider());
        assertEquals("SANDBOX", sent.getDeliveryMode());
        assertEquals("654321", sent.getSandboxOtpCode());

        // Wrong code returns INVALID without deleting Redis session
        AppException wrongEx = assertThrows(AppException.class, () -> eotpService.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("SMS")
                .target("0905556666")
                .purpose("REGISTER")
                .otpCode("111111")
                .build()));
        assertEquals(ErrorCode.OTP_INVALID_OR_EXPIRED, wrongEx.getErrorCode());

        // Valid code succeeds and deletes Redis session immediately
        OtpVerifyResponse verified = eotpService.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("SMS")
                .target("0905556666")
                .purpose("REGISTER")
                .otpCode("654321")
                .build());
        assertTrue(verified.isVerified());
        assertNotNull(verified.getVerificationToken());

        // Re-verifying fails because session was deleted
        assertThrows(AppException.class, () -> eotpService.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("SMS")
                .target("0905556666")
                .purpose("REGISTER")
                .otpCode("654321")
                .build()));

        server.verify();
    }

    @Test
    void eotpPopupSessionPassthroughAndResultVerification() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8087");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://localhost:8087/internal/otp/send"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"channel\":\"SMS\",\"provider\":\"EOTP\",\"mode\":\"SANDBOX\",\"status\":\"SANDBOX_SENT\",\"messageId\":\"eotp-pop-1\",\"externalManaged\":true,\"popupSession\":\"eops_demo_session\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:8087/internal/otp/verify"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"verified\":true,\"status\":\"OK\",\"remainingAttempts\":0}",
                        MediaType.APPLICATION_JSON));

        AuthOtpService eotpService = new AuthOtpService(
                otpStore,
                userRepository,
                hubIamAccountRepository,
                auditLogRepository,
                passwordEncoder,
                otpProperties,
                builder.build(),
                "internal-test-token");

        when(userRepository.findFirstByPhoneNumber("0907778888")).thenReturn(Optional.empty());
        OtpSendResponse sent = eotpService.sendPublicOtp(SendOtpRequest.builder()
                .channel("SMS")
                .target("0907778888")
                .purpose("REGISTER")
                .build());
        assertEquals("eops_demo_session", sent.getPopupSession());

        OtpVerifyResponse verified = eotpService.verifyPublicOtp(VerifyOtpRequest.builder()
                .challengeId(sent.getChallengeId())
                .channel("SMS")
                .target("0907778888")
                .purpose("REGISTER")
                .popupResult("eopr_verified_token")
                .build());
        assertTrue(verified.isVerified());
        assertNotNull(verified.getVerificationToken());
        server.verify();
    }

    @Test
    void validatesEmailPhoneAndPurposeEdgeCases() {
        // Invalid emails
        for (String bad : new String[] { "", "no-at.com", "a b@c.com", "a@b@c.com", "a@.com", "a@b.", "a@b..com", "a@localhost" }) {
            assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                    .channel("EMAIL").target(bad).purpose("REGISTER").build()));
        }
        // Invalid channel & purpose
        assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                .channel("PUSH").target("a@b.com").purpose("REGISTER").build()));
        assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL").target("a@b.com").purpose("UNKNOWN").build()));
        // Invalid VN phone
        assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                .channel("SMS").target("12345").purpose("REGISTER").build()));
        assertThrows(AppException.class, () -> service.normalizeVietnamPhone(""));

        // Duplicate email during REGISTER
        when(userRepository.existsByEmail("taken@logivern.online")).thenReturn(true);
        assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL").target("taken@logivern.online").purpose("REGISTER").build()));

        // Missing user during FORGOT_PASSWORD email
        when(userRepository.findByEmailIgnoreCase("missing@logivern.online")).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL").target("missing@logivern.online").purpose("FORGOT_PASSWORD").build()));
    }

    @Test
    void accountStatusAndEmailVerificationAndTokenServiceFlow() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("carol")
                .email("carol@logivern.online")
                .phoneNumber("0912345678")
                .emailVerified(false)
                .phoneVerified(true)
                .build();
        when(userRepository.findByUsername("carol")).thenReturn(Optional.of(user));
        when(userRepository.existsByEmail("carol@logivern.online")).thenReturn(true);

        AccountVerificationStatusResponse initial = service.getAccountVerificationStatus("carol");
        assertFalse(initial.isEmailVerified());
        assertTrue(initial.isPhoneVerified());

        OtpSendResponse sent = service.sendAccountVerificationOtp("carol", AccountOtpSendRequest.builder()
                .channel("EMAIL")
                .target("carol@logivern.online")
                .build());
        AccountVerificationStatusResponse after = service.verifyAccountContactOtp("carol", AccountOtpVerifyRequest.builder()
                .challengeId(sent.getChallengeId())
                .otpCode(sent.getSandboxOtpCode())
                .build());
        assertTrue(after.isEmailVerified());
        assertNotNull(after.getEmailVerifiedAt());

        // Blank verification token is rejected cleanly
        assertThrows(AppException.class, () -> service.consumeVerifiedToken("", "REGISTER", "a@b.com", null));
        assertThrows(AppException.class, () -> service.consumeVerifiedToken("nonexistent", "REGISTER", "a@b.com", null));
    }

    @Test
    void dispatchesEmailOtpViaNotificationServiceInternalEndpoint() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8087");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://localhost:8087/internal/otp/send"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"channel\":\"EMAIL\",\"provider\":\"BREVO\",\"mode\":\"LIVE\",\"status\":\"SENT\",\"messageId\":\"brevo-1\"}",
                        MediaType.APPLICATION_JSON));

        AuthOtpService liveEmailService = new AuthOtpService(
                otpStore,
                userRepository,
                hubIamAccountRepository,
                auditLogRepository,
                passwordEncoder,
                otpProperties,
                builder.build(),
                "internal-test-token");

        when(userRepository.existsByEmail("live@logivern.online")).thenReturn(false);
        OtpSendResponse sent = liveEmailService.sendPublicOtp(SendOtpRequest.builder()
                .channel("EMAIL")
                .target("live@logivern.online")
                .purpose("REGISTER")
                .build());
        assertEquals("LIVE", sent.getDeliveryMode());
        assertEquals("BREVO", sent.getDeliveryProvider());
        server.verify();
    }
}
