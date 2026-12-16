package com.ccadro.payment.observability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.kafka.clients.admin.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.mock.env.MockEnvironment;

class KafkaOffsetsTest {
    @Test
    void disabledModeDoesNotConstructAnAdminClientOrClaimZeroLag() {
        var calls = new AtomicInteger();
        var probe = new KafkaOffsets(
                new KafkaProperties(),
                new MockEnvironment().withProperty("ccadro.evidence.kafka-enabled", "false"),
                config -> {
                    calls.incrementAndGet();
                    throw new AssertionError("Broker must not be contacted");
                });
        try {
            probe.start();
            probe.sample();
            assertEquals(0, calls.get());
            assertEquals("DISABLED", probe.snapshot().get("status"));
            assertFalse(probe.snapshot().containsKey("lag"));
        } finally {
            probe.close();
        }
    }

    @Test
    void brokerFailureClosesTheProbeClientAndNeverBecomesAvailable() {
        var admin = mock(Admin.class);
        var topics = mock(DescribeTopicsResult.class);
        when(admin.describeTopics(anyCollection())).thenReturn(topics);
        var failed = new org.apache.kafka.common.internals.KafkaFutureImpl<java.util.Map<String, TopicDescription>>();
        failed.completeExceptionally(
                new org.apache.kafka.common.errors.TimeoutException("Synthetic unavailable broker"));
        when(topics.allTopicNames()).thenReturn(failed);
        var probe = new KafkaOffsets(new KafkaProperties(), new MockEnvironment(), config -> admin);
        try {
            probe.sample();
            assertEquals("UNAVAILABLE", probe.snapshot().get("status"));
            assertNotNull(probe.snapshot().get("observedAt"));
            verify(admin).close(Duration.ofMillis(500));
        } finally {
            probe.close();
        }
    }
}
