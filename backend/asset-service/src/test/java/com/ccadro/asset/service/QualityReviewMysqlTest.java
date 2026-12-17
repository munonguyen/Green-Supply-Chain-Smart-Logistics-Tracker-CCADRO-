package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.repository.custom.QualityReviewRepositoryCustomImpl;
import com.ccadro.database.MySqlDataSource;
import com.ccadro.pagination.PageInput;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".*(warehouse_fix_|gateway_release_e2e_).*")
class QualityReviewMysqlTest {
    static AnnotationConfigApplicationContext context;
    static QualityReviewService service;
    static JdbcTemplate jdbc;
    UUID driver, review;

    @Configuration
    @EnableTransactionManagement
    static class Config {
        @Bean
        DataSource dataSource() {
            return new MySqlDataSource(new DriverManagerDataSource(
                    System.getenv("MYSQL_TEST_URL"),
                    System.getenv("MYSQL_TEST_USER"),
                    System.getenv("MYSQL_TEST_PASSWORD")));
        }

        @Bean
        JdbcTemplate jdbc(DataSource ds) {
            return new JdbcTemplate(ds);
        }

        @Bean
        PlatformTransactionManager transactions(DataSource ds) {
            return new DataSourceTransactionManager(ds);
        }

        @Bean
        QualityReviewService quality(JdbcTemplate jdbc) {
            return new QualityReviewService(
                    new QualityReviewRepositoryCustomImpl(jdbc),
                    new com.ccadro.asset.validation.QualityReviewValidator());
        }
    }

    @BeforeAll
    static void open() {
        context = new AnnotationConfigApplicationContext(Config.class);
        service = context.getBean(QualityReviewService.class);
        jdbc = context.getBean(JdbcTemplate.class);
    }

    @AfterAll
    static void close() {
        if (context != null) context.close();
    }

    @BeforeEach
    void fixture() {
        driver = UUID.randomUUID();
        review = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO driver(id,driver_code,full_name) VALUES (?,?,?)",
                driver.toString(),
                "QUALITY-" + driver.toString().substring(0, 8),
                "Tài xế kiểm thử");
        jdbc.update(
                "INSERT INTO driver_review(id,driver_id,author_name,rating,comment,submitted_by) VALUES (?,?,?,?,?,?)",
                review.toString(),
                driver.toString(),
                "Khách kiểm thử",
                2,
                "Giao hàng chậm",
                "test_customer");
    }

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM quality_review_actions WHERE review_id=?", review.toString());
        jdbc.update("DELETE FROM driver_review WHERE id=?", review.toString());
        jdbc.update("DELETE FROM driver WHERE id=?", driver.toString());
    }

    QualityReviewHandlingRequest request(String status, String result, long version) {
        return new QualityReviewHandlingRequest(status, "Liên hệ khách hàng và đối chiếu chuyến", result, version);
    }

    @Test
    void requiresIntakeAndOutcomeThenPreservesCustomerContentAndAudit() {
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.handle(review, request("RESOLVED", "Đã xác minh", 0), "reviewer"))
                        .getStatusCode()
                        .value());
        var progress = service.handle(review, request("IN_PROGRESS", null, 0), "reviewer");
        assertEquals(1, progress.version());
        assertEquals(
                400,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.handle(review, request("RESOLVED", "  ", 1), "reviewer"))
                        .getStatusCode()
                        .value());
        var result = service.handle(
                review, request("RESOLVED", "Đã phản hồi khách hàng và điều chỉnh thời gian giao", 1), "reviewer");
        assertEquals("RESOLVED", result.handlingStatus());
        assertEquals("reviewer", result.handledBy());
        assertNotNull(result.handledAt());
        assertEquals(2, result.rating());
        assertEquals("Giao hàng chậm", result.comment());
        assertEquals(
                2,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM quality_review_actions WHERE review_id=?",
                        Integer.class,
                        review.toString()));
        assertEquals(
                409,
                assertThrows(
                                ResponseStatusException.class,
                                () -> service.handle(review, request("IN_PROGRESS", null, 2), "other"))
                        .getStatusCode()
                        .value());
    }

    @Test
    void concurrentReviewersCannotOverwriteEachOther() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        Callable<Integer> save = () -> {
            start.await();
            try {
                service.handle(
                        review,
                        request("IN_PROGRESS", null, 0),
                        Thread.currentThread().getName());
                return 200;
            } catch (ResponseStatusException e) {
                return e.getStatusCode().value();
            }
        };
        try {
            var a = pool.submit(save);
            var b = pool.submit(save);
            start.countDown();
            var results = new ArrayList<>(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)));
            Collections.sort(results);
            assertEquals(List.of(200, 409), results);
            assertEquals(
                    1,
                    jdbc.queryForObject("SELECT version FROM driver_review WHERE id=?", Long.class, review.toString()));
            assertEquals(
                    1,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM quality_review_actions WHERE review_id=?",
                            Integer.class,
                            review.toString()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void listIsBoundedAndRejectsInvalidInputs() {
        var page = new PageInput();
        page.setSize(1);
        page.setIncludeTotal(false);
        assertTrue(service.list(page, null).content().size() <= 1);
        assertNull(service.list(page, null).totalElements());
        page.setQ("%_'");
        assertDoesNotThrow(() -> service.list(page, "OPEN"));
        assertThrows(ResponseStatusException.class, () -> service.list(page, "UNKNOWN"));
        page.setSize(101);
        assertThrows(ResponseStatusException.class, () -> service.list(page, null));
    }
}
