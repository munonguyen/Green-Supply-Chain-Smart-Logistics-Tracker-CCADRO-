package com.ccadro.gateway.configuration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

/** Redis-time token bucket. One atomic script is shared by every Gateway instance. */
@Component
public final class QuotaService {
    public record Decision(boolean allowed, long retryAfterSeconds, int remaining) {}

    private static final RedisScript<List> SCRIPT = RedisScript.of(
            """
      local rate = tonumber(ARGV[1]) / tonumber(ARGV[2])
      local capacity = tonumber(ARGV[3])
      local clock = redis.call('TIME')
      local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
      local previous = redis.call('HMGET', KEYS[1], 'tokens', 'at')
      local tokens = tonumber(previous[1]) or capacity
      local last = tonumber(previous[2]) or now
      now = math.max(now, last)
      tokens = math.min(capacity, tokens + (now - last) * rate)
      local allowed = 0
      local wait = 0
      if tokens >= 1 then
        tokens = tokens - 1
        allowed = 1
      else
        wait = math.max(1, math.ceil((1 - tokens) / rate / 1000))
      end
      redis.call('HSET', KEYS[1], 'tokens', tokens, 'at', now)
      redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / rate) + tonumber(ARGV[2]))
      return {allowed, wait, math.floor(tokens)}
      """,
            List.class);
    private final ReactiveStringRedisTemplate redis;
    private final GatewayPolicy policy;

    public QuotaService(ReactiveStringRedisTemplate redis, GatewayPolicy policy) {
        this.redis = redis;
        this.policy = policy;
    }

    public Mono<Decision> consume(String group, String identity, int limit, int burst) {
        if (limit < 1 || burst < 1) return Mono.error(new IllegalArgumentException("Invalid quota"));
        if (!policy.isRateLimitEnabled()) return Mono.just(new Decision(true, 0, burst));
        return redis.execute(
                        SCRIPT,
                        List.of(key(group, identity)),
                        List.of(
                                Integer.toString(limit),
                                Long.toString(policy.getQuotaWindow().toMillis()),
                                Integer.toString(burst)))
                .single()
                .map(value -> new Decision(
                        number(value.get(0)) == 1, number(value.get(1)), Math.toIntExact(number(value.get(2)))))
                .timeout(Duration.ofSeconds(2));
    }

    private static long number(Object value) {
        return value instanceof Number n ? n.longValue() : Long.parseLong(value.toString());
    }

    static String key(String group, String identity) {
        return "ccadro:gateway:bucket:v2:" + group + ":" + hash(identity);
    }

    static String hash(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
