package com.ccadro.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

@AutoConfiguration(after = RedisAutoConfiguration.class)
public class CatalogCacheConfiguration {
  @Bean
  @ConditionalOnMissingBean
  CatalogCache catalogCache(
      StringRedisTemplate redis,
      ObjectMapper json,
      @Value("${ccadro.cache.prefix:verdant:catalog:v1:}") String prefix,
      @Value("${ccadro.cache.ttl-seconds:60}") long ttl) {
    return new CatalogCache(redis, json, prefix, ttl);
  }
}
