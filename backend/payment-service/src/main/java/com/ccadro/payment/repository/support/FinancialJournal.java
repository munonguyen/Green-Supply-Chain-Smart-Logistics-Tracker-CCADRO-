package com.ccadro.payment.repository.support;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.database.utils.SqlValues;
import com.zaxxer.hikari.HikariDataSource;

import io.micrometer.core.instrument.MeterRegistry;

/** Separate bounded autocommit pool. It never participates in the money transaction. */
@Repository
public class FinancialJournal {
    private final HikariDataSource pool;
    private final JdbcTemplate jdbc;
    private final MeterRegistry meters;

    public FinancialJournal(DataSourceProperties source, MeterRegistry meters) {
        this.meters = meters;
        pool = source.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        pool.setPoolName("financial-journal");
        pool.setMaximumPoolSize(2);
        pool.setMinimumIdle(0);
        pool.setConnectionTimeout(750);
        pool.setInitializationFailTimeout(-1);
        jdbc = new JdbcTemplate(pool);
        jdbc.setQueryTimeout(1);
    }

    public void update(String sql, Object... arguments) {
        try {
            jdbc.update(sql, SqlValues.parameters(arguments));
        } catch (Exception error) {
            meters.counter("verdant.observability.journal.failures").increment();
            LoggerFactory.getLogger("financial.workflow")
                    .error(
                            "event=observability.journal.failed error_type={}",
                            error.getClass().getSimpleName());
        }
    }

    @PreDestroy
    public void close() {
        pool.close();
    }
}
