package com.ccadro.cache;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.*;
import org.springframework.transaction.support.*;

class CatalogCacheTest {
  record Entry(String name) {}

  @Test
  void repeatedReadsHitCacheAndCorruptDataFallsBackToDatabase() {
    var redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> ops = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(ops);
    var stored = new HashMap<String, String>();
    when(ops.get(anyString())).thenAnswer(i -> stored.get(i.getArgument(0)));
    doAnswer(
            i -> {
              stored.put(i.getArgument(0), i.getArgument(1));
              return null;
            })
        .when(ops)
        .set(anyString(), anyString(), any(Duration.class));
    var cache = new CatalogCache(redis, new ObjectMapper(), "test:", 60);
    var queries = new AtomicInteger();
    java.util.function.Supplier<List<Entry>> source =
        () -> {
          queries.incrementAndGet();
          return List.of(new Entry("READ"));
        };
    assertEquals(source.get(), cache.getList("roles", Entry.class, source));
    cache.getList("roles", Entry.class, source);
    assertEquals(2, queries.get()); // One explicit expected-value read, one cache miss.
    stored.put("test:roles:0", "malformed JSON");
    assertEquals(List.of(new Entry("READ")), cache.getList("roles", Entry.class, source));
    assertEquals(3, queries.get());
    when(ops.get(anyString()))
        .thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("offline"));
    assertEquals(List.of(new Entry("READ")), cache.getList("roles", Entry.class, source));
    assertEquals(4, queries.get());
  }

  @Test
  void invalidationWaitsForCommitAndAConcurrentOldLoaderCannotRepopulateNewGeneration() {
    var redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> ops = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(ops);
    var cache = new CatalogCache(redis, new ObjectMapper(), "test:", 60);
    TransactionSynchronizationManager.initSynchronization();
    try {
      cache.invalidateAfterCommit("roles");
      verifyNoInteractions(redis);
      // Rollback: Spring never calls afterCommit.
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
    cache.getList(
        "roles",
        Entry.class,
        () -> {
          cache.invalidateAfterCommit("roles");
          return List.of(new Entry("old"));
        });
    verify(ops).set(eq("test:roles:generation"), anyString());
    verify(ops).set(eq("test:roles:0"), anyString(), eq(Duration.ofSeconds(60)));
  }
}
