package com.ccadro.cache;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@EnabledIfEnvironmentVariable(named = "REDIS_TEST_HOST", matches = "localhost|127\\.0\\.0\\.1")
class CatalogCacheRedisTest {
  public record Reference(String name) {}

  @Test
  void realRedisSharesCatalogAcrossInstancesAndInvalidationForcesANewDatabaseRead() {
    var factory =
        new LettuceConnectionFactory(
            System.getenv("REDIS_TEST_HOST"),
            Integer.parseInt(System.getenv().getOrDefault("REDIS_TEST_PORT", "6379")));
    factory.afterPropertiesSet();
    factory.start();
    var redis = new StringRedisTemplate(factory);
    String prefix = "test:" + UUID.randomUUID() + ":";
    try {
      var first = new CatalogCache(redis, new ObjectMapper(), prefix, 60);
      var second = new CatalogCache(redis, new ObjectMapper(), prefix, 60);
      var queries = new AtomicInteger();
      java.util.function.Supplier<List<Reference>> source =
          () -> List.of(new Reference("revision-" + queries.incrementAndGet()));
      assertEquals(
          first.getList("fuels", Reference.class, source),
          second.getList("fuels", Reference.class, source));
      assertEquals(1, queries.get());
      long ttl = Objects.requireNonNull(redis.getExpire(prefix + "fuels:0"));
      assertTrue(ttl > 0 && ttl <= 60);
      second.invalidateAfterCommit("fuels");
      assertEquals("revision-2", first.getList("fuels", Reference.class, source).get(0).name());
      assertEquals(2, queries.get());
    } finally {
      Set<String> keys = redis.keys(prefix + "*");
      if (keys != null && !keys.isEmpty()) redis.delete(keys);
      factory.destroy();
    }
  }
}
