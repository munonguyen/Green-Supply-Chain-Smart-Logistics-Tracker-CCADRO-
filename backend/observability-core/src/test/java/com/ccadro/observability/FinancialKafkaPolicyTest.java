package com.ccadro.observability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import org.springframework.test.util.ReflectionTestUtils;

class FinancialKafkaPolicyTest {
  @Test
  @SuppressWarnings("unchecked")
  void recordAckUsesSynchronousCommitsAndFailedDltPublicationCannotBeConsideredHandled() {
    ConsumerFactory<Object, Object> consumers = mock(ConsumerFactory.class);
    KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
    ProducerFactory<Object, Object> producers = mock(ProducerFactory.class);
    when(template.getProducerFactory()).thenReturn(producers);
    when(producers.getConfigurationProperties()).thenReturn(Map.of());
    when(template.send(any(ProducerRecord.class)))
        .thenReturn(
            CompletableFuture.failedFuture(new IllegalStateException("Broker unavailable")));
    ObjectProvider<FinancialKafkaConfiguration.RecoveryAudit> audit = mock(ObjectProvider.class);
    when(audit.orderedStream()).thenAnswer(i -> Stream.empty());
    var factory =
        new FinancialKafkaConfiguration()
            .financialFactory(
                consumers, template, audit, "evidence", "evidence.dlq", true, true, 2);
    assertEquals(ContainerProperties.AckMode.RECORD, factory.getContainerProperties().getAckMode());
    assertTrue(factory.getContainerProperties().isSyncCommits());
    var handler = (DefaultErrorHandler) ReflectionTestUtils.getField(factory, "commonErrorHandler");
    assertNotNull(handler);
    var record = new ConsumerRecord<Object, Object>("evidence", 0, 7L, "key", "invalid");
    boolean handled =
        handler.handleOne(
            new PermanentMessageException("Invalid message", new IllegalArgumentException()),
            record,
            mock(Consumer.class),
            mock(MessageListenerContainer.class));
    assertFalse(handled, "A failed DLT send must retain the original record for reprocessing");
    verify(template).send(any(ProducerRecord.class));
  }

  @Test
  void disabledKafkaKeepsFactoryWiredWithoutBrokerMetadataCalls() {
    var consumers = mock(ConsumerFactory.class);
    var template = mock(KafkaTemplate.class);
    var producers = mock(ProducerFactory.class);
    when(template.getProducerFactory()).thenReturn(producers);
    when(producers.getConfigurationProperties()).thenReturn(Map.of());
    new org.springframework.boot.test.context.runner.ApplicationContextRunner()
        .withConfiguration(
            org.springframework.boot.autoconfigure.AutoConfigurations.of(
                org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration
                    .class))
        .withUserConfiguration(FinancialKafkaConfiguration.class)
        .withPropertyValues(
            "ccadro.observability.financial-kafka-enabled=true",
            "ccadro.observability.kafka-runtime-enabled=false",
            "spring.kafka.listener.auto-startup=true")
        .withBean(
            KafkaAdmin.class,
            () ->
                new KafkaAdmin(
                    Map.of(
                        "bootstrap.servers",
                        "127.0.0.1:1",
                        "default.api.timeout.ms",
                        1000,
                        "request.timeout.ms",
                        500)))
        .withBean(ConsumerFactory.class, () -> consumers)
        .withBean(KafkaTemplate.class, () -> template)
        .run(
            context -> {
              assertNull(context.getStartupFailure());
              assertEquals("disabled", context.getBean(KafkaAdmin.class).clusterId());
              var factory =
                  context.getBean(
                      "financialKafkaListenerContainerFactory",
                      ConcurrentKafkaListenerContainerFactory.class);
              assertFalse(factory.getContainerProperties().isObservationEnabled());
              assertFalse(factory.createContainer("stopped-topic").isAutoStartup());
              assertTrue(factory.getContainerProperties().isSyncCommits());
              verify(template).setObservationEnabled(false);
            });
  }
}
