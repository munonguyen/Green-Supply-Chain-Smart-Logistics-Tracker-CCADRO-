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

/** Atomic bounded fixed-window quotas. Redis errors propagate: protected traffic fails closed. */
@Component
public final class QuotaService {
  private static final RedisScript<Long> SCRIPT = RedisScript.of("""
      local count = tonumber(redis.call('GET', KEYS[1]) or '0')
      if count >= tonumber(ARGV[1]) then return 0 end
      count = redis.call('INCR', KEYS[1])
      if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end
      return 1
      """, Long.class);
  private final ReactiveStringRedisTemplate redis;
  private final GatewayPolicy policy;
  public QuotaService(ReactiveStringRedisTemplate redis, GatewayPolicy policy) { this.redis = redis; this.policy = policy; }
  public Mono<Boolean> allow(String group, String identity, int limit) {
    if (!policy.isRateLimitEnabled()) return Mono.just(true);
    String key = "ccadro:gateway:quota:" + group + ":" + hash(identity);
    return redis.execute(SCRIPT, List.of(key), List.of(Integer.toString(limit), Long.toString(policy.getQuotaWindow().toMillis())))
        .single().map(value -> value == 1).timeout(Duration.ofSeconds(2));
  }
  static String hash(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
  }
}
