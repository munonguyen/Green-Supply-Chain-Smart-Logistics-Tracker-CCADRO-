package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import io.lettuce.core.ClientOptions;

class RedisFailoverConfigurationTest {
    @Test
    void disconnectedQueuesAreBoundedAndInvalidRecoveryBudgetsRejected() {
        var configuration = new RedisFailoverConfiguration();
        assertThrows(IllegalArgumentException.class, () -> configuration.boundedRedisConnections(Duration.ZERO));
        var builder = ClientOptions.builder();
        configuration.boundedRedisConnections(Duration.ofSeconds(5)).customize(builder);
        var options = builder.build();
        assertEquals(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS, options.getDisconnectedBehavior());
        assertEquals(256, options.getRequestQueueSize());
        assertTrue(options.isAutoReconnect());
        assertEquals(Duration.ofSeconds(2), options.getSocketOptions().getConnectTimeout());
    }
}
