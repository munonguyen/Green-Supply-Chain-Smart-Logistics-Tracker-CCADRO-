package com.ccadro.identity.service;

import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Ephemeral OTP store backed by Redis with TTL, rate-limiting, overwrite-on-resend,
 * and atomic Lua verification + delete-on-use (no SQL OTP table, no OTP blacklist).
 *
 * <p>Key layout:
 * <ul>
 *   <li>{@code ccadro:otp:{purpose}:{channel}:{target}} (Hash, TTL 300s)</li>
 *   <li>{@code ccadro:otp:id:{challengeId}} (String -&gt; OTP Hash key, TTL 300s)</li>
 *   <li>{@code ccadro:otp:vtok:{verificationToken}} (JSON VerifiedOtpContext, TTL 600s)</li>
 *   <li>{@code ccadro:otp:cooldown:{purpose}:{channel}:{target}} (String, TTL 60s)</li>
 *   <li>{@code ccadro:otp:rl:send:{channel}:{target}} (Counter, TTL 3600s)</li>
 *   <li>{@code ccadro:otp:rl:verify:{channel}:{target}} (Counter, TTL 900s)</li>
 * </ul>
 *
 * <p>When {@link StringRedisTemplate} is absent (e.g. unit tests without Redis), falls back
 * to a synchronized in-memory TTL store preserving identical atomic semantics.
 */
@Component
@Slf4j
public class RedisOtpStore {
    static final String OTP_KEY_PREFIX = "ccadro:otp:";
    static final String OTP_ID_PREFIX = "ccadro:otp:id:";
    static final String VTOK_PREFIX = "ccadro:otp:vtok:";
    static final String COOLDOWN_PREFIX = "ccadro:otp:cooldown:";
    static final String RL_SEND_PREFIX = "ccadro:otp:rl:send:";
    static final String RL_VERIFY_PREFIX = "ccadro:otp:rl:verify:";

    static final Duration SEND_WINDOW = Duration.ofHours(1);
    static final Duration VERIFY_WINDOW = Duration.ofMinutes(15);

    private static final String FIELD_CHALLENGE_ID = "challengeId";
    private static final String FIELD_OTP_HASH = "otpHash";
    private static final String FIELD_ATTEMPTS = "attempts";
    private static final String FIELD_MAX_ATTEMPTS = "maxAttempts";
    private static final String FIELD_CHANNEL = "channel";
    private static final String FIELD_PURPOSE = "purpose";
    private static final String FIELD_TARGET = "target";
    private static final String FIELD_USERNAME = "username";
    private static final String FIELD_EXTERNAL_PROVIDER = "externalProvider";
    private static final String FIELD_EXTERNAL_REQUEST_ID = "externalRequestId";

    private static final List<Object> CONTEXT_FIELDS = List.of(
            FIELD_CHALLENGE_ID,
            FIELD_CHANNEL,
            FIELD_TARGET,
            FIELD_PURPOSE,
            FIELD_USERNAME,
            FIELD_EXTERNAL_PROVIDER,
            FIELD_EXTERNAL_REQUEST_ID);

    static final DefaultRedisScript<List> VERIFY_AND_DELETE_OTP_SCRIPT;
    static final DefaultRedisScript<String> CONSUME_VERIFICATION_TOKEN_SCRIPT;

    static {
        VERIFY_AND_DELETE_OTP_SCRIPT = new DefaultRedisScript<>();
        VERIFY_AND_DELETE_OTP_SCRIPT.setResultType(List.class);
        VERIFY_AND_DELETE_OTP_SCRIPT.setScriptText("""
                local otpKey = KEYS[1]
                local idKey = KEYS[2]
                if redis.call('EXISTS', otpKey) == 0 then
                    return {'NOT_FOUND', '0'}
                end
                local fields = redis.call('HMGET', otpKey, 'otpHash', 'attempts', 'maxAttempts', 'purpose', 'channel', 'target', 'username', 'challengeId')
                local storedHash = fields[1] or ''
                local attempts = tonumber(fields[2] or '0')
                local maxAttempts = tonumber(fields[3] or '5')
                local storedPurpose = fields[4] or ''
                local storedChannel = fields[5] or ''
                local storedTarget = fields[6] or ''
                local storedUsername = fields[7] or ''
                local storedChallengeId = fields[8] or ''
                if storedPurpose ~= ARGV[1] or storedChannel ~= ARGV[2] or storedTarget ~= ARGV[3] then
                    return {'MISMATCH', '0'}
                end
                if ARGV[5] ~= '' and storedUsername ~= ARGV[5] then
                    return {'MISMATCH', '0'}
                end
                if ARGV[6] ~= '' and storedChallengeId ~= ARGV[6] then
                    return {'NOT_FOUND', '0'}
                end
                if attempts >= maxAttempts then
                    redis.call('DEL', otpKey, idKey)
                    return {'LOCKED', '0'}
                end
                local suppliedHash = ARGV[4] or ''
                local diff = (#storedHash == #suppliedHash) and 0 or 1
                if diff == 0 then
                    for i = 1, #storedHash do
                        if string.byte(storedHash, i) ~= string.byte(suppliedHash, i) then
                            diff = 1
                        end
                    end
                end
                if diff == 0 then
                    redis.call('DEL', otpKey, idKey)
                    return {'OK', '0', storedChannel, storedTarget, storedPurpose, storedUsername}
                end
                local nextAttempts = redis.call('HINCRBY', otpKey, 'attempts', 1)
                if nextAttempts >= maxAttempts then
                    redis.call('DEL', otpKey, idKey)
                    return {'LOCKED', '0'}
                end
                return {'INVALID', tostring(maxAttempts - nextAttempts)}
                """);

        CONSUME_VERIFICATION_TOKEN_SCRIPT = new DefaultRedisScript<>();
        CONSUME_VERIFICATION_TOKEN_SCRIPT.setResultType(String.class);
        CONSUME_VERIFICATION_TOKEN_SCRIPT.setScriptText("""
                local val = redis.call('GET', KEYS[1])
                if not val then
                    return nil
                end
                redis.call('DEL', KEYS[1])
                return val
                """);
    }

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    // Synchronized in-memory fallback used ONLY when StringRedisTemplate is null (unit tests).
    private final Object inMemoryLock = new Object();
    private final Map<String, InMemoryOtpEntry> inMemoryOtps = new HashMap<>();
    private final Map<String, InMemoryStringEntry> inMemoryStrings = new HashMap<>();
    private final Map<String, InMemoryCounterEntry> inMemoryCounters = new HashMap<>();

    @Autowired
    public RedisOtpStore(
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        if (redisTemplate == null) {
            log.warn("StringRedisTemplate is not available; RedisOtpStore is using in-memory atomic fallback.");
        }
    }

    public static String otpKey(String purpose, String channel, String target) {
        return OTP_KEY_PREFIX + purpose + ":" + channel + ":" + target;
    }

    public static String idKey(String challengeId) {
        return OTP_ID_PREFIX + challengeId;
    }

    public static String verificationTokenKey(String token) {
        return VTOK_PREFIX + token;
    }

    public static String cooldownKey(String purpose, String channel, String target) {
        return COOLDOWN_PREFIX + purpose + ":" + channel + ":" + target;
    }

    public static String sendRateLimitKey(String channel, String target) {
        return RL_SEND_PREFIX + channel + ":" + target;
    }

    public static String verifyRateLimitKey(String channel, String target) {
        return RL_VERIFY_PREFIX + channel + ":" + target;
    }

    public void enforceSendRateLimit(String channel, String target, String purpose, int maxSendsPerHour) {
        String cdKey = cooldownKey(purpose, channel, target);
        String rlKey = sendRateLimitKey(channel, target);
        if (redisTemplate != null) {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(cdKey))) {
                throw new AppException(ErrorCode.OTP_COOLDOWN_ACTIVE);
            }
            String countRaw = redisTemplate.opsForValue().get(rlKey);
            if (countRaw != null && parseLongSafe(countRaw) >= maxSendsPerHour) {
                throw new AppException(ErrorCode.OTP_RATE_LIMITED);
            }
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            if (getInMemoryString(cdKey, now).isPresent()) {
                throw new AppException(ErrorCode.OTP_COOLDOWN_ACTIVE);
            }
            if (getInMemoryCounter(rlKey, now) >= maxSendsPerHour) {
                throw new AppException(ErrorCode.OTP_RATE_LIMITED);
            }
        }
    }

    public void recordSendRateLimit(String channel, String target, String purpose, int cooldownSeconds) {
        String cdKey = cooldownKey(purpose, channel, target);
        String rlKey = sendRateLimitKey(channel, target);
        Duration cooldownTtl = Duration.ofSeconds(Math.max(1, cooldownSeconds));
        if (redisTemplate != null) {
            redisTemplate.opsForValue().set(cdKey, "1", cooldownTtl);
            Long count = redisTemplate.opsForValue().increment(rlKey);
            if (count != null && count == 1L) {
                redisTemplate.expire(rlKey, SEND_WINDOW);
            }
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            inMemoryStrings.put(cdKey, new InMemoryStringEntry("1", now + cooldownTtl.toMillis()));
            incrementInMemoryCounter(rlKey, SEND_WINDOW, now);
        }
    }

    public void enforceVerifyRateLimit(String channel, String target, int maxVerifyPer15Min) {
        String rlKey = verifyRateLimitKey(channel, target);
        if (redisTemplate != null) {
            Long count = redisTemplate.opsForValue().increment(rlKey);
            if (count != null && count == 1L) {
                redisTemplate.expire(rlKey, VERIFY_WINDOW);
            }
            if (count != null && count > maxVerifyPer15Min) {
                throw new AppException(
                        ErrorCode.OTP_RATE_LIMITED,
                        "Bạn đã thử xác thực OTP quá nhiều lần trong 15 phút. Vui lòng thử lại sau.");
            }
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            long count = incrementInMemoryCounter(rlKey, VERIFY_WINDOW, now);
            if (count > maxVerifyPer15Min) {
                throw new AppException(
                        ErrorCode.OTP_RATE_LIMITED,
                        "Bạn đã thử xác thực OTP quá nhiều lần trong 15 phút. Vui lòng thử lại sau.");
            }
        }
    }

    public void storeOtp(
            String challengeId,
            String purpose,
            String channel,
            String target,
            String username,
            String otpHash,
            int maxAttempts,
            Duration ttl) {
        storeOtp(challengeId, purpose, channel, target, username, otpHash, maxAttempts, ttl, "", "");
    }

    public void storeOtp(
            String challengeId,
            String purpose,
            String channel,
            String target,
            String username,
            String otpHash,
            int maxAttempts,
            Duration ttl,
            String externalProvider,
            String externalRequestId) {
        String targetOtpKey = otpKey(purpose, channel, target);
        String newIdKey = idKey(challengeId);
        String safeUsername = username != null ? username : "";
        String safeExtProvider = externalProvider != null ? externalProvider : "";
        String safeExtRequestId = externalRequestId != null ? externalRequestId : "";

        if (redisTemplate != null) {
            // Invalidate previous challengeId index before overwriting the OTP hash.
            peekChallengeId(targetOtpKey).ifPresent(oldId -> {
                if (!oldId.equals(challengeId)) {
                    redisTemplate.delete(idKey(oldId));
                }
            });
            Map<String, String> hash = new HashMap<>();
            hash.put(FIELD_CHALLENGE_ID, challengeId);
            hash.put(FIELD_OTP_HASH, otpHash != null ? otpHash : "");
            hash.put(FIELD_ATTEMPTS, "0");
            hash.put(FIELD_MAX_ATTEMPTS, String.valueOf(Math.max(1, maxAttempts)));
            hash.put(FIELD_CHANNEL, channel);
            hash.put(FIELD_PURPOSE, purpose);
            hash.put(FIELD_TARGET, target);
            hash.put(FIELD_USERNAME, safeUsername);
            hash.put(FIELD_EXTERNAL_PROVIDER, safeExtProvider);
            hash.put(FIELD_EXTERNAL_REQUEST_ID, safeExtRequestId);
            redisTemplate.opsForHash().putAll(targetOtpKey, hash);
            redisTemplate.expire(targetOtpKey, ttl);
            redisTemplate.opsForValue().set(newIdKey, targetOtpKey, ttl);
            return;
        }

        long now = System.currentTimeMillis();
        long expiresAt = now + ttl.toMillis();
        synchronized (inMemoryLock) {
            InMemoryOtpEntry previous = inMemoryOtps.get(targetOtpKey);
            if (previous != null && !previous.challengeId.equals(challengeId)) {
                inMemoryStrings.remove(idKey(previous.challengeId));
            }
            inMemoryOtps.put(
                    targetOtpKey,
                    new InMemoryOtpEntry(
                            challengeId,
                            otpHash != null ? otpHash : "",
                            0,
                            Math.max(1, maxAttempts),
                            channel,
                            purpose,
                            target,
                            safeUsername,
                            safeExtProvider,
                            safeExtRequestId,
                            expiresAt));
            inMemoryStrings.put(newIdKey, new InMemoryStringEntry(targetOtpKey, expiresAt));
        }
    }

    public void deleteOtp(String otpKey, String challengeId) {
        String challengeIdKey = idKey(challengeId);
        if (redisTemplate != null) {
            redisTemplate.delete(List.of(otpKey, challengeIdKey));
            return;
        }
        synchronized (inMemoryLock) {
            inMemoryOtps.remove(otpKey);
            inMemoryStrings.remove(challengeIdKey);
        }
    }

    public Optional<String> resolveKeyByChallengeId(UUID challengeId) {
        if (challengeId == null) {
            return Optional.empty();
        }
        String key = idKey(challengeId.toString());
        if (redisTemplate != null) {
            return Optional.ofNullable(redisTemplate.opsForValue().get(key)).filter(s -> !s.isBlank());
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            return getInMemoryString(key, now).filter(s -> !s.isBlank());
        }
    }

    /**
     * Reads ONLY {@code challengeId} from the OTP hash (never reads {@code otpHash})
     * so {@link AuthOtpService} can compute HMAC-SHA256 before executing the atomic Lua script.
     */
    public Optional<String> peekChallengeId(String otpKey) {
        if (redisTemplate != null) {
            Object raw = redisTemplate.opsForHash().get(otpKey, FIELD_CHALLENGE_ID);
            if (raw == null) {
                return Optional.empty();
            }
            String value = String.valueOf(raw);
            return value.isBlank() ? Optional.empty() : Optional.of(value);
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            InMemoryOtpEntry entry = getInMemoryOtp(otpKey, now);
            return entry == null ? Optional.empty() : Optional.of(entry.challengeId);
        }
    }

    /**
     * Reads ONLY non-secret challenge metadata (never reads {@code otpHash}).
     */
    public Optional<ChallengeMetadata> peekChallengeContext(String otpKey) {
        if (redisTemplate != null) {
            List<Object> values = redisTemplate.opsForHash().multiGet(otpKey, CONTEXT_FIELDS);
            if (values == null || values.size() < 5 || values.get(0) == null) {
                return Optional.empty();
            }
            return Optional.of(new ChallengeMetadata(
                    stringOrEmpty(values.get(0)),
                    stringOrEmpty(values.get(1)),
                    stringOrEmpty(values.get(2)),
                    stringOrEmpty(values.get(3)),
                    stringOrEmpty(values.get(4)),
                    values.size() > 5 ? stringOrEmpty(values.get(5)) : "",
                    values.size() > 6 ? stringOrEmpty(values.get(6)) : ""));
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            InMemoryOtpEntry entry = getInMemoryOtp(otpKey, now);
            if (entry == null) {
                return Optional.empty();
            }
            return Optional.of(new ChallengeMetadata(
                    entry.challengeId,
                    entry.channel,
                    entry.target,
                    entry.purpose,
                    entry.username,
                    entry.externalProvider,
                    entry.externalRequestId));
        }
    }

    public VerifyResult verifyAndDeleteOtp(
            String otpKey,
            String challengeId,
            String expectedPurpose,
            String expectedChannel,
            String expectedTarget,
            String expectedUsername,
            String computedOtpHash) {
        String challengeIdKey = idKey(challengeId);
        String safeExpectedUser = expectedUsername != null ? expectedUsername : "";

        if (redisTemplate != null) {
            List<?> res = redisTemplate.execute(
                    VERIFY_AND_DELETE_OTP_SCRIPT,
                    List.of(otpKey, challengeIdKey),
                    expectedPurpose,
                    expectedChannel,
                    expectedTarget,
                    computedOtpHash,
                    safeExpectedUser,
                    challengeId);
            if (res == null || res.isEmpty()) {
                return VerifyResult.of(VerifyStatus.NOT_FOUND, 0, null);
            }
            String statusRaw = String.valueOf(res.get(0));
            int remaining = res.size() > 1 ? (int) parseLongSafe(String.valueOf(res.get(1))) : 0;
            VerifyStatus status = parseVerifyStatus(statusRaw);
            String username = (status == VerifyStatus.OK && res.size() > 5) ? stringOrEmpty(res.get(5)) : null;
            return VerifyResult.of(status, remaining, username);
        }

        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            InMemoryOtpEntry entry = getInMemoryOtp(otpKey, now);
            if (entry == null) {
                return VerifyResult.of(VerifyStatus.NOT_FOUND, 0, null);
            }
            if (!entry.purpose.equals(expectedPurpose)
                    || !entry.channel.equals(expectedChannel)
                    || !entry.target.equals(expectedTarget)) {
                return VerifyResult.of(VerifyStatus.MISMATCH, 0, null);
            }
            if (!safeExpectedUser.isEmpty() && !entry.username.equals(safeExpectedUser)) {
                return VerifyResult.of(VerifyStatus.MISMATCH, 0, null);
            }
            if (!entry.challengeId.equals(challengeId)) {
                return VerifyResult.of(VerifyStatus.NOT_FOUND, 0, null);
            }
            if (entry.attempts >= entry.maxAttempts) {
                inMemoryOtps.remove(otpKey);
                inMemoryStrings.remove(challengeIdKey);
                return VerifyResult.of(VerifyStatus.LOCKED, 0, null);
            }
            boolean matched = MessageDigest.isEqual(
                    entry.otpHash.getBytes(StandardCharsets.UTF_8),
                    computedOtpHash.getBytes(StandardCharsets.UTF_8));
            if (matched) {
                inMemoryOtps.remove(otpKey);
                inMemoryStrings.remove(challengeIdKey);
                return VerifyResult.of(VerifyStatus.OK, 0, entry.username);
            }
            entry.attempts += 1;
            if (entry.attempts >= entry.maxAttempts) {
                inMemoryOtps.remove(otpKey);
                inMemoryStrings.remove(challengeIdKey);
                return VerifyResult.of(VerifyStatus.LOCKED, 0, null);
            }
            return VerifyResult.of(VerifyStatus.INVALID, entry.maxAttempts - entry.attempts, null);
        }
    }

    public void storeVerificationToken(String token, VerifiedOtpContext context, Duration ttl) {
        String key = verificationTokenKey(token);
        String json = serializeContext(context);
        if (redisTemplate != null) {
            redisTemplate.opsForValue().set(key, json, ttl);
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (inMemoryLock) {
            inMemoryStrings.put(key, new InMemoryStringEntry(json, now + ttl.toMillis()));
        }
    }

    public Optional<VerifiedOtpContext> consumeVerificationToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String key = verificationTokenKey(token.trim());
        String raw;
        if (redisTemplate != null) {
            raw = redisTemplate.execute(CONSUME_VERIFICATION_TOKEN_SCRIPT, List.of(key));
        } else {
            long now = System.currentTimeMillis();
            synchronized (inMemoryLock) {
                Optional<String> existing = getInMemoryString(key, now);
                if (existing.isPresent()) {
                    inMemoryStrings.remove(key);
                    raw = existing.get();
                } else {
                    raw = null;
                }
            }
        }
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(deserializeContext(raw));
    }

    private String serializeContext(VerifiedOtpContext context) {
        try {
            return objectMapper.writeValueAsString(context);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize OTP verification context", ex);
        }
    }

    private VerifiedOtpContext deserializeContext(String raw) {
        try {
            return objectMapper.readValue(raw, VerifiedOtpContext.class);
        } catch (JsonProcessingException ex) {
            log.warn("Invalid OTP verification token payload discarded");
            return null;
        }
    }

    private InMemoryOtpEntry getInMemoryOtp(String key, long now) {
        InMemoryOtpEntry entry = inMemoryOtps.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAtMillis <= now) {
            inMemoryOtps.remove(key);
            inMemoryStrings.remove(idKey(entry.challengeId));
            return null;
        }
        return entry;
    }

    private Optional<String> getInMemoryString(String key, long now) {
        InMemoryStringEntry entry = inMemoryStrings.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.expiresAtMillis <= now) {
            inMemoryStrings.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value);
    }

    private long getInMemoryCounter(String key, long now) {
        InMemoryCounterEntry entry = inMemoryCounters.get(key);
        if (entry == null) {
            return 0L;
        }
        if (entry.expiresAtMillis <= now) {
            inMemoryCounters.remove(key);
            return 0L;
        }
        return entry.count;
    }

    private long incrementInMemoryCounter(String key, Duration window, long now) {
        InMemoryCounterEntry entry = inMemoryCounters.get(key);
        if (entry == null || entry.expiresAtMillis <= now) {
            entry = new InMemoryCounterEntry(1L, now + window.toMillis());
            inMemoryCounters.put(key, entry);
            return 1L;
        }
        entry.count += 1L;
        return entry.count;
    }

    private static VerifyStatus parseVerifyStatus(String raw) {
        return switch (raw) {
            case "OK" -> VerifyStatus.OK;
            case "INVALID" -> VerifyStatus.INVALID;
            case "LOCKED" -> VerifyStatus.LOCKED;
            case "MISMATCH" -> VerifyStatus.MISMATCH;
            default -> VerifyStatus.NOT_FOUND;
        };
    }

    private static String stringOrEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static long parseLongSafe(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    public enum VerifyStatus {
        OK,
        INVALID,
        LOCKED,
        NOT_FOUND,
        MISMATCH
    }

    public record VerifyResult(VerifyStatus status, int remainingAttempts, String username) {
        static VerifyResult of(VerifyStatus status, int remainingAttempts, String username) {
            return new VerifyResult(status, remainingAttempts, username);
        }
    }

    public record ChallengeMetadata(
            String challengeId,
            String channel,
            String target,
            String purpose,
            String username,
            String externalProvider,
            String externalRequestId) {
        public boolean isExternalManaged() {
            return externalProvider != null
                    && !externalProvider.isBlank()
                    && externalRequestId != null
                    && !externalRequestId.isBlank();
        }
    }

    private static final class InMemoryOtpEntry {
        final String challengeId;
        final String otpHash;
        int attempts;
        final int maxAttempts;
        final String channel;
        final String purpose;
        final String target;
        final String username;
        final String externalProvider;
        final String externalRequestId;
        final long expiresAtMillis;

        InMemoryOtpEntry(
                String challengeId,
                String otpHash,
                int attempts,
                int maxAttempts,
                String channel,
                String purpose,
                String target,
                String username,
                String externalProvider,
                String externalRequestId,
                long expiresAtMillis) {
            this.challengeId = challengeId;
            this.otpHash = otpHash;
            this.attempts = attempts;
            this.maxAttempts = maxAttempts;
            this.channel = channel;
            this.purpose = purpose;
            this.target = target;
            this.username = username;
            this.externalProvider = externalProvider;
            this.externalRequestId = externalRequestId;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private record InMemoryStringEntry(String value, long expiresAtMillis) {}

    private static final class InMemoryCounterEntry {
        long count;
        final long expiresAtMillis;

        InMemoryCounterEntry(long count, long expiresAtMillis) {
            this.count = count;
            this.expiresAtMillis = expiresAtMillis;
        }
    }
}
