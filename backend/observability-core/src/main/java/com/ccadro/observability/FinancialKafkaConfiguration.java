package com.ccadro.observability;

import java.time.Duration;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;

/** At least once. A DB/inbox commit or confirmed DLT publication must precede offset commit. */
@org.springframework.boot.autoconfigure.AutoConfiguration(
    afterName = "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration")
@org.springframework.boot.autoconfigure.condition.ConditionalOnClass(KafkaTemplate.class)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "ccadro.observability.financial-kafka-enabled",
    havingValue = "true")
public class FinancialKafkaConfiguration {
  public interface RecoveryAudit {
    void recovered(
        org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record, Exception failure);
  }

  @Bean({"financialKafkaListenerContainerFactory", "reliableKafkaListenerContainerFactory"})
  public ConcurrentKafkaListenerContainerFactory<Object, Object> financialFactory(
      ConsumerFactory<Object, Object> consumers,
      KafkaTemplate<Object, Object> kafka,
      ObjectProvider<RecoveryAudit> audit,
      @Value("${ccadro.kafka.payment-evidence-topic:ccadro.payment.evidence.v1}")
          String evidenceTopic,
      @Value("${ccadro.kafka.payment-evidence-dlq-topic:ccadro.payment.evidence.dlq}")
          String evidenceDlt,
      @Value("${ccadro.observability.kafka-runtime-enabled:true}") boolean kafkaEnabled,
      @Value("${spring.kafka.listener.auto-startup:true}") boolean autoStartup,
      @Value("${spring.kafka.listener.concurrency:2}") int concurrency) {
    var factory = new ConcurrentKafkaListenerContainerFactory<Object, Object>();
    factory.setConsumerFactory(consumers);
    if (concurrency < 1 || concurrency > 16)
      throw new IllegalArgumentException("Invalid Kafka concurrency");
    factory.setConcurrency(concurrency);
    factory.setAutoStartup(autoStartup && kafkaEnabled);
    factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
    factory.getContainerProperties().setSyncCommits(true);
    factory.getContainerProperties().setSyncCommitTimeout(Duration.ofSeconds(5));
    factory.getContainerProperties().setObservationEnabled(kafkaEnabled);
    var recoverer =
        new DeadLetterPublishingRecoverer(
            kafka,
            (record, error) ->
                new TopicPartition(
                    record.topic().equals(evidenceTopic) ? evidenceDlt : record.topic() + ".DLT",
                    -1));
    recoverer.setFailIfSendResultIsError(true);
    recoverer.setWaitForSendResultTimeout(Duration.ofSeconds(6));
    var handler =
        new DefaultErrorHandler(
            (record, error) -> {
              recoverer.accept(record, error);
              audit.orderedStream().forEach(sink -> sink.recovered(record, error));
            },
            new FixedBackOff(1000L, 2L));
    handler.addNotRetryableExceptions(
        PermanentMessageException.class,
        IllegalArgumentException.class,
        com.fasterxml.jackson.core.JsonProcessingException.class);
    handler.setAckAfterHandle(true);
    factory.setCommonErrorHandler(handler);
    return factory;
  }

  @Bean
  public static org.springframework.beans.factory.config.BeanPostProcessor
      kafkaObservationPostProcessor(
          @Value("${ccadro.observability.kafka-runtime-enabled:true}") boolean kafkaEnabled) {
    return new org.springframework.beans.factory.config.BeanPostProcessor() {
      public Object postProcessAfterInitialization(Object bean, String name) {
        if (!kafkaEnabled && bean instanceof KafkaAdmin admin) {
          admin.setAutoCreate(false);
          admin.setClusterId("disabled");
        }
        if (bean instanceof KafkaTemplate<?, ?> template)
          template.setObservationEnabled(kafkaEnabled);
        return bean;
      }
    };
  }
}
