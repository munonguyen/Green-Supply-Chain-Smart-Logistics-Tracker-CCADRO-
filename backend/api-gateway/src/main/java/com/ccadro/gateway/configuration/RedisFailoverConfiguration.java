package com.ccadro.gateway.configuration;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;

/** Command timeouts alone do not close a blackholed TCP socket or rediscover a Sentinel primary. */
@Configuration(proxyBeanMethods = false)
public class RedisFailoverConfiguration {
    @Bean
    LettuceClientOptionsBuilderCustomizer boundedRedisConnections(
            @Value("${gateway.security.redis-blackhole-timeout:5s}") Duration blackholeTimeout) {
        if (blackholeTimeout.compareTo(Duration.ofSeconds(1)) < 0
                || blackholeTimeout.compareTo(Duration.ofMinutes(1)) > 0)
            throw new IllegalArgumentException("Redis blackhole timeout must be between 1 and 60 seconds");
        return builder -> builder.autoReconnect(true)
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .requestQueueSize(256)
                .socketOptions(SocketOptions.builder()
                        .connectTimeout(Duration.ofSeconds(2))
                        .keepAlive(SocketOptions.KeepAliveOptions.builder()
                                .enable()
                                .idle(Duration.ofSeconds(3))
                                .interval(Duration.ofSeconds(1))
                                .count(3)
                                .build())
                        .tcpUserTimeout(SocketOptions.TcpUserTimeoutOptions.builder()
                                .enable()
                                .tcpUserTimeout(blackholeTimeout)
                                .build())
                        .build());
    }
}
