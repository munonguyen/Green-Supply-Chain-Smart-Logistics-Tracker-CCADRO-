package com.ccadro.notification.service;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import org.springframework.kafka.support.SendResult;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.kafka.test.utils.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.ccadro.notification.dto.response.EmergencyNotificationResponse;
import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.listener.EmergencyNotificationKafkaListener;
import com.ccadro.observability.FinancialKafkaConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Real KRaft broker + real MySQL, no mail provider. Faults are injected at the service boundary.
 */
@SpringJUnitConfig(NotificationEventSqlTest.Config.class)
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "CCADRO_KAFKA_BROKER_TESTS", matches = "true")
class KafkaDeliverySqlTest {
    static EmbeddedKafkaKraftBroker broker;

    @Autowired
    EmergencyNotificationService service;

    @Autowired
    JdbcTemplate jdbc;

    ConcurrentMessageListenerContainer<Object, Object> container;
    DefaultKafkaProducerFactory<String, String> producers;
    KafkaTemplate<String, String> kafka;
    Admin admin;
    String topic, group;
    final CountDownLatch releaseRetry = new CountDownLatch(1);
    final List<UUID> ids = new ArrayList<>();

    @BeforeAll
    static void broker() {
        broker = new EmbeddedKafkaKraftBroker(1, 3);
        broker.brokerProperties(Map.of(
                "auto.create.topics.enable",
                "false",
                "offsets.topic.num.partitions",
                "1",
                "log.segment.bytes",
                "1048576",
                "offsets.topic.segment.bytes",
                "1048576"));
        broker.afterPropertiesSet();
    }

    @AfterAll
    static void stopBroker() {
        if (broker != null) broker.destroy();
    }

    void start(boolean createDlt, EmergencyNotificationService boundary, CountDownLatch failedDlt) {
        topic = "audit.emergency." + UUID.randomUUID();
        group = "audit-" + UUID.randomUUID();
        broker.addTopics(new NewTopic(topic, 3, (short) 1));
        if (createDlt) broker.addTopics(new NewTopic(topic + ".DLT", 3, (short) 1));
        var properties = KafkaTestUtils.producerProps(broker);
        properties.put(ProducerConfig.ACKS_CONFIG, "all");
        properties.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        properties.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1500);
        properties.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 1500);
        properties.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 5000);
        producers = new DefaultKafkaProducerFactory<>(properties, new StringSerializer(), new StringSerializer());
        kafka = new KafkaTemplate<>(producers) {
            @Override
            public CompletableFuture<SendResult<String, String>> send(ProducerRecord<String, String> record) {
                try {
                    var future = super.send(record);
                    if (record.topic().endsWith(".DLT"))
                        future.whenComplete((r, error) -> {
                            if (error != null) failedDlt.countDown();
                        });
                    return future;
                } catch (RuntimeException error) {
                    if (record.topic().endsWith(".DLT")) failedDlt.countDown();
                    throw error;
                }
            }
        };
        var consumerProperties = KafkaTestUtils.consumerProps(group, "false", broker);
        consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        var consumers = new DefaultKafkaConsumerFactory<String, String>(
                consumerProperties, new StringDeserializer(), new StringDeserializer());
        var audit = new StaticListableBeanFactory().getBeanProvider(FinancialKafkaConfiguration.RecoveryAudit.class);
        @SuppressWarnings({"rawtypes", "unchecked"})
        var factory = new FinancialKafkaConfiguration()
                .financialFactory(
                        (ConsumerFactory) consumers,
                        (KafkaTemplate) kafka,
                        audit,
                        "unused",
                        "unused.dlq",
                        true,
                        true,
                        1);
        container = (ConcurrentMessageListenerContainer<Object, Object>) factory.createContainer(topic);
        var listener = new EmergencyNotificationKafkaListener(boundary, new ObjectMapper());
        container.getContainerProperties().setMessageListener((MessageListener<String, String>) listener::onRecord);
        container.start();
        ContainerTestUtils.waitForAssignment(container, 3);
        admin = Admin.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                broker.getBrokersAsString(),
                AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG,
                5000,
                AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG,
                2000));
    }

    long offset() throws Exception {
        var at = admin.listConsumerGroupOffsets(group)
                .partitionsToOffsetAndMetadata()
                .get(5, TimeUnit.SECONDS)
                .get(new TopicPartition(topic, 0));
        return at == null ? -1 : at.offset();
    }

    @AfterEach
    void cleanup() {
        releaseRetry.countDown();
        if (container != null) container.stop();
        if (admin != null) admin.close(Duration.ofSeconds(2));
        if (producers != null) producers.destroy();
        for (var id : ids) {
            jdbc.update("DELETE FROM emergency_notification WHERE event_id=?", id.toString());
            jdbc.update("DELETE FROM notification_event_inbox WHERE event_id=?", id.toString());
        }
    }

    @Test
    void sqlFailureDoesNotCommitOffsetAndReplayDoesNotDuplicateNotification() throws Exception {
        var retries = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var boundary = new EmergencyNotificationService(null, null, null) {
            @Override
            public EmergencyNotificationResponse dispatchEmergencyNotification(EmergencyNotificationEvent event) {
                int call = calls.incrementAndGet();
                if (call == 1)
                    throw new org.springframework.jdbc.CannotGetJdbcConnectionException("Synthetic DB outage");
                if (call == 2) {
                    retries.countDown();
                    try {
                        if (!releaseRetry.await(20, TimeUnit.SECONDS))
                            throw new IllegalStateException("Test retry gate timeout");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                }
                return service.dispatchEmergencyNotification(event);
            }
        };
        start(true, boundary, new CountDownLatch(1));
        UUID id = UUID.randomUUID();
        ids.add(id);
        String payload = "{\"eventId\":\""
                + id
                + "\",\"eventType\":\"AUDIT_KAFKA\",\"title\":\"Synthetic\",\"message\":\"Synthetic\"}";
        var first = kafka.send(topic, 0, id.toString(), payload)
                .get(10, TimeUnit.SECONDS)
                .getRecordMetadata();
        assertTrue(retries.await(15, TimeUnit.SECONDS));
        assertTrue(offset() <= first.offset());
        assertEquals(
                0,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM emergency_notification WHERE event_id=?", Integer.class, id.toString()));
        releaseRetry.countDown();
        await().atMost(Duration.ofSeconds(30)).ignoreExceptions().until(() -> offset() == first.offset() + 1);
        var replay = kafka.send(topic, 0, id.toString(), payload)
                .get(10, TimeUnit.SECONDS)
                .getRecordMetadata();
        await().atMost(Duration.ofSeconds(30)).ignoreExceptions().until(() -> offset() == replay.offset() + 1);
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM emergency_notification WHERE event_id=?", Integer.class, id.toString()));
    }

    @Test
    void failedDltSendRetainsOffsetUntilDeadLetterTopicRecovers() throws Exception {
        var failed = new CountDownLatch(1);
        start(false, service, failed);
        var record =
                kafka.send(topic, 0, "invalid", "{}").get(10, TimeUnit.SECONDS).getRecordMetadata();
        assertTrue(failed.await(15, TimeUnit.SECONDS));
        assertTrue(offset() <= record.offset());
        broker.addTopics(new NewTopic(topic + ".DLT", 3, (short) 1));
        await().atMost(Duration.ofSeconds(30)).ignoreExceptions().until(() -> offset() == record.offset() + 1);
        var props = KafkaTestUtils.consumerProps("dlt-audit-" + UUID.randomUUID(), "false", broker);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new DefaultKafkaConsumerFactory<String, String>(
                        props, new StringDeserializer(), new StringDeserializer())
                .createConsumer()) {
            consumer.subscribe(List.of(topic + ".DLT"));
            assertEquals(
                    "{}",
                    KafkaTestUtils.getSingleRecord(consumer, topic + ".DLT", Duration.ofSeconds(20))
                            .value());
        }
    }
}
