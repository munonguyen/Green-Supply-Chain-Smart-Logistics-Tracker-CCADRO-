package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RedisOtpStoreTest {
    private StringRedisTemplate redisTemplate;
    private HashOperations<String, Object, Object> hashOps;
    private ValueOperations<String, String> valueOps;
    private RedisOtpStore store;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        store = new RedisOtpStore(redisTemplate, new ObjectMapper());
    }

    @Test
    void storeOtpSetsHashWithTtlIndexAndDeletesPreviousIndex() {
        String otpKey = RedisOtpStore.otpKey("REGISTER", "EMAIL", "u@test.vn");
        when(hashOps.get(otpKey, "challengeId")).thenReturn("old-id");

        store.storeOtp("new-id", "REGISTER", "EMAIL", "u@test.vn", "", "hash-abc", 5, Duration.ofSeconds(300));

        verify(redisTemplate).delete(RedisOtpStore.idKey("old-id"));
        verify(hashOps).putAll(eq(otpKey), anyMap());
        verify(redisTemplate).expire(otpKey, Duration.ofSeconds(300));
        verify(valueOps).set(RedisOtpStore.idKey("new-id"), otpKey, Duration.ofSeconds(300));
    }

    @Test
    void verifyAndDeleteOtpExecutesLuaScriptAndMapsStatuses() {
        String otpKey = RedisOtpStore.otpKey("REGISTER", "EMAIL", "u@test.vn");
        String idKey = RedisOtpStore.idKey("cid-1");

        when(redisTemplate.execute(
                eq(RedisOtpStore.VERIFY_AND_DELETE_OTP_SCRIPT),
                eq(List.of(otpKey, idKey)),
                any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of("OK", "0", "EMAIL", "u@test.vn", "REGISTER", ""))
                .thenReturn(List.of("INVALID", "4"))
                .thenReturn(List.of("LOCKED", "0"))
                .thenReturn(List.of("NOT_FOUND", "0"))
                .thenReturn(List.of("MISMATCH", "0"));

        RedisOtpStore.VerifyResult ok = store.verifyAndDeleteOtp(otpKey, "cid-1", "REGISTER", "EMAIL", "u@test.vn", "", "h");
        assertEquals(RedisOtpStore.VerifyStatus.OK, ok.status());

        RedisOtpStore.VerifyResult invalid = store.verifyAndDeleteOtp(otpKey, "cid-1", "REGISTER", "EMAIL", "u@test.vn", "", "h");
        assertEquals(RedisOtpStore.VerifyStatus.INVALID, invalid.status());
        assertEquals(4, invalid.remainingAttempts());

        RedisOtpStore.VerifyResult locked = store.verifyAndDeleteOtp(otpKey, "cid-1", "REGISTER", "EMAIL", "u@test.vn", "", "h");
        assertEquals(RedisOtpStore.VerifyStatus.LOCKED, locked.status());

        RedisOtpStore.VerifyResult notFound = store.verifyAndDeleteOtp(otpKey, "cid-1", "REGISTER", "EMAIL", "u@test.vn", "", "h");
        assertEquals(RedisOtpStore.VerifyStatus.NOT_FOUND, notFound.status());

        RedisOtpStore.VerifyResult mismatch = store.verifyAndDeleteOtp(otpKey, "cid-1", "REGISTER", "EMAIL", "u@test.vn", "", "h");
        assertEquals(RedisOtpStore.VerifyStatus.MISMATCH, mismatch.status());
    }

    @Test
    void consumeVerificationTokenUsesAtomicLuaGetAndDelete() {
        String key = RedisOtpStore.verificationTokenKey("tok-1");
        when(redisTemplate.execute(eq(RedisOtpStore.CONSUME_VERIFICATION_TOKEN_SCRIPT), eq(List.of(key))))
                .thenReturn("{\"channel\":\"EMAIL\",\"target\":\"u@test.vn\",\"purpose\":\"REGISTER\",\"username\":\"\"}")
                .thenReturn(null);

        Optional<VerifiedOtpContext> first = store.consumeVerificationToken("tok-1");
        assertTrue(first.isPresent());
        assertEquals("EMAIL", first.get().channel());
        assertEquals("u@test.vn", first.get().target());
        assertEquals("REGISTER", first.get().purpose());

        assertTrue(store.consumeVerificationToken("tok-1").isEmpty());
    }

    @Test
    void rateLimitsAndCooldownsUseExpectedRedisTtls() {
        String cdKey = RedisOtpStore.cooldownKey("REGISTER", "EMAIL", "u@test.vn");
        String sendKey = RedisOtpStore.sendRateLimitKey("EMAIL", "u@test.vn");
        String verifyKey = RedisOtpStore.verifyRateLimitKey("EMAIL", "u@test.vn");

        when(redisTemplate.hasKey(cdKey)).thenReturn(true);
        AppException cdEx = assertThrows(AppException.class, () ->
                store.enforceSendRateLimit("EMAIL", "u@test.vn", "REGISTER", 10));
        assertEquals(ErrorCode.OTP_COOLDOWN_ACTIVE, cdEx.getErrorCode());

        when(redisTemplate.hasKey(cdKey)).thenReturn(false);
        when(valueOps.get(sendKey)).thenReturn("10");
        AppException sendRlEx = assertThrows(AppException.class, () ->
                store.enforceSendRateLimit("EMAIL", "u@test.vn", "REGISTER", 10));
        assertEquals(ErrorCode.OTP_RATE_LIMITED, sendRlEx.getErrorCode());

        when(valueOps.increment(sendKey)).thenReturn(1L);
        store.recordSendRateLimit("EMAIL", "u@test.vn", "REGISTER", 60);
        verify(valueOps).set(cdKey, "1", Duration.ofSeconds(60));
        verify(redisTemplate).expire(sendKey, RedisOtpStore.SEND_WINDOW);

        when(valueOps.increment(verifyKey)).thenReturn(1L).thenReturn(16L);
        store.enforceVerifyRateLimit("EMAIL", "u@test.vn", 15);
        verify(redisTemplate).expire(verifyKey, RedisOtpStore.VERIFY_WINDOW);

        AppException verifyRlEx = assertThrows(AppException.class, () ->
                store.enforceVerifyRateLimit("EMAIL", "u@test.vn", 15));
        assertEquals(ErrorCode.OTP_RATE_LIMITED, verifyRlEx.getErrorCode());
    }
}
