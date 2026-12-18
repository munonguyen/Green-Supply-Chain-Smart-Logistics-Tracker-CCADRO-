package com.ccadro.notification.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.concurrent.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.mapper.EmergencyNotificationMapper;
import com.ccadro.notification.repository.EmergencyNotificationRepository;

@SpringJUnitConfig(NotificationEventSqlTest.Config.class)
@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class NotificationEventSqlTest {
    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = EmergencyNotificationRepository.class)
    static class Config {
        @Bean
        DriverManagerDataSource dataSource() {
            return new DriverManagerDataSource(
                    System.getenv("MYSQL_TEST_URL"),
                    System.getenv("MYSQL_TEST_USER"),
                    System.getenv("MYSQL_TEST_PASSWORD"));
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DriverManagerDataSource ds) {
            var bean = new LocalContainerEntityManagerFactoryBean();
            bean.setDataSource(ds);
            bean.setPackagesToScan("com.ccadro.notification.entity");
            bean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            bean.setJpaPropertyMap(Map.of(
                    "hibernate.hbm2ddl.auto",
                    "none",
                    "hibernate.type.preferred_uuid_jdbc_type",
                    "CHAR",
                    "hibernate.type.preferred_instant_jdbc_type",
                    "TIMESTAMP",
                    "hibernate.jdbc.time_zone",
                    "UTC"));
            return bean;
        }

        @Bean
        PlatformTransactionManager transactionManager(jakarta.persistence.EntityManagerFactory emf) {
            return new JpaTransactionManager(emf);
        }

        @Bean
        JdbcTemplate jdbc(DriverManagerDataSource ds) {
            return new JdbcTemplate(ds);
        }

        @Bean
        SseStreamService sse() {
            return new SseStreamService();
        }

        @Bean
        EmergencyNotificationService notifications(EmergencyNotificationRepository repo, SseStreamService sse) {
            return new EmergencyNotificationService(
                    repo, org.mapstruct.factory.Mappers.getMapper(EmergencyNotificationMapper.class), sse);
        }
    }

    @Autowired
    EmergencyNotificationService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    final List<UUID> ids = new ArrayList<>();

    EmergencyNotificationEvent event() {
        UUID id = UUID.randomUUID();
        ids.add(id);
        return EmergencyNotificationEvent.builder()
                .eventId(id)
                .eventType("AUDIT_RELIABILITY")
                .title("Synthetic notification")
                .message("Synthetic message")
                .build();
    }

    @AfterEach
    void cleanup() {
        for (var id : ids) {
            jdbc.update("DELETE FROM emergency_notification WHERE event_id=?", id.toString());
            jdbc.update("DELETE FROM notification_event_inbox WHERE event_id=?", id.toString());
        }
    }

    @Test
    void concurrentHttpAndKafkaReplayCommitOneNotification() throws Exception {
        var event = event();
        var pool = Executors.newFixedThreadPool(3);
        var start = new CountDownLatch(1);
        try {
            var results = new ArrayList<Future<UUID>>();
            for (int i = 0; i < 3; i++)
                results.add(pool.submit(() -> {
                    start.await();
                    return service.dispatchEmergencyNotification(event).getId();
                }));
            start.countDown();
            var ids = new HashSet<UUID>();
            for (var result : results) ids.add(result.get(15, TimeUnit.SECONDS));
            assertEquals(1, ids.size());
            assertEquals(
                    1,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM emergency_notification WHERE event_id=?",
                            Integer.class,
                            event.getEventId().toString()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rollbackReleasesInboxKeySoTheRecordCanBeRetried() {
        var event = event();
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).execute(status -> {
            service.dispatchEmergencyNotification(event);
            throw new IllegalStateException("Synthetic failure");
        }));
        assertEquals(
                0,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM notification_event_inbox WHERE event_id=?",
                        Integer.class,
                        event.getEventId().toString()));
        service.dispatchEmergencyNotification(event);
        assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM emergency_notification WHERE event_id=?",
                        Integer.class,
                        event.getEventId().toString()));
    }
}
