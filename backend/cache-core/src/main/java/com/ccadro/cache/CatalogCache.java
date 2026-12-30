package com.ccadro.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Reference/catalog data only. Never use this cache as the authority for access decisions. */
public class CatalogCache {
  private static final Logger log = LoggerFactory.getLogger(CatalogCache.class);
  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final String prefix;
  private final Duration ttl;

  public CatalogCache(StringRedisTemplate redis, ObjectMapper json, String prefix, long seconds) {
    this.redis = redis;
    this.json = json;
    this.prefix = prefix;
    this.ttl = Duration.ofSeconds(Math.max(1, Math.min(seconds, 300)));
  }

  public <T> List<T> getList(String catalog, Class<T> type, Supplier<List<T>> source) {
    String key = null;
    try {
      String generation = redis.opsForValue().get(prefix + catalog + ":generation");
      key = prefix + catalog + ":" + (generation == null ? "0" : generation);
      String cached = redis.opsForValue().get(key);
      if (cached != null) return json.readerForListOf(type).readValue(cached);
    } catch (Exception unavailable) {
      log.debug(
          "catalog.cache.read_failed catalog={} type={}",
          catalog,
          unavailable.getClass().getSimpleName());
    }
    List<T> loaded = source.get(); // Database failures must propagate, not be retried or hidden.
    if (key != null) {
      String writeKey = key;
      try {
        String payload = json.writeValueAsString(loaded);
        afterCommit(
            () -> {
              try {
                redis.opsForValue().set(writeKey, payload, ttl);
              } catch (RuntimeException unavailable) {
                log.debug("catalog.cache.write_failed catalog={}", catalog);
              }
            });
      } catch (Exception serialization) {
        log.debug("catalog.cache.serialization_failed catalog={}", catalog);
      }
    }
    return loaded;
  }

  public void invalidateAfterCommit(String catalog) {
    afterCommit(
        () -> {
          try {
            // New generation prevents a concurrent, slow pre-commit loader from repopulating this
            // key.
            redis.opsForValue().set(prefix + catalog + ":generation", UUID.randomUUID().toString());
          } catch (RuntimeException unavailable) {
            log.warn(
                "catalog.cache.invalidate_failed catalog={} max_stale_seconds={}",
                catalog,
                ttl.toSeconds());
          }
        });
  }

  private void afterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              action.run();
            }
          });
    } else action.run();
  }
}
