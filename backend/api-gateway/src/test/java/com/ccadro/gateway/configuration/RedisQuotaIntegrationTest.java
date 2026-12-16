package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@EnabledIfEnvironmentVariable(named = "GATEWAY_REDIS_TEST_PORT", matches = "[0-9]+")
class RedisQuotaIntegrationTest {
    LettuceConnectionFactory factory;
    ReactiveStringRedisTemplate redis;

    @BeforeEach
    void connect() {
        factory = new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("GATEWAY_REDIS_TEST_PORT")));
        factory.afterPropertiesSet();
        factory.start();
        redis = new ReactiveStringRedisTemplate(factory);
        redis.hasKey("quota-test-warmup").block(Duration.ofSeconds(5));
    }

    @AfterEach
    void close() {
        factory.destroy();
    }

    @Test
    void twoGatewaysShareBurstAndAccountsAndGroupsAreIsolated() {
        var policy = new GatewayPolicy();
        var a = new QuotaService(redis, policy);
        var b = new QuotaService(redis, policy);
        String user = UUID.randomUUID().toString();
        String key = QuotaService.key("integration", user);
        try {
            var values = Flux.range(0, 50)
                    .flatMap(i -> (i % 2 == 0 ? a : b).consume("integration", user, 1, 5))
                    .collectList()
                    .block(Duration.ofSeconds(10));
            assertEquals(
                    5, values.stream().filter(QuotaService.Decision::allowed).count());
            var denied = a.consume("integration", user, 1, 5).block();
            assertFalse(denied.allowed());
            assertEquals(0, denied.remaining());
            assertTrue(denied.retryAfterSeconds() > 0 && denied.retryAfterSeconds() <= 60);
            assertTrue(a.consume("other-group", user, 1, 1).block().allowed());
            assertTrue(a.consume("integration", user + "-other", 1, 1).block().allowed());
            var ttl = redis.getExpire(key).block();
            assertTrue(ttl.toMillis() > 0 && ttl.toMillis() <= 360000);
        } finally {
            redis.delete(key, QuotaService.key("other-group", user), QuotaService.key("integration", user + "-other"))
                    .block();
        }
    }

    @Test
    void refillsContinuouslyAndIdleBucketExpires() {
        var policy = new GatewayPolicy();
        policy.setQuotaWindow(Duration.ofSeconds(1));
        var service = new QuotaService(redis, policy);
        String user = UUID.randomUUID().toString();
        String key = QuotaService.key("refill", user);
        try {
            assertTrue(service.consume("refill", user, 1, 1).block().allowed());
            assertFalse(service.consume("refill", user, 1, 1).block().allowed());
            Mono.delay(Duration.ofMillis(1100)).block();
            assertTrue(service.consume("refill", user, 1, 1).block().allowed());
            Mono.delay(Duration.ofMillis(2150)).block();
            assertFalse(redis.hasKey(key).block());
        } finally {
            redis.delete(key).block();
        }
    }
}
