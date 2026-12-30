package com.ccadro.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DocumentConfigurationTest {
  @Test
  void archiveIsAvailableAfterJdbcAndTransactionManagerAreConfigured() {
    new ApplicationContextRunner()
        .withBean(DataSource.class, () -> mock(DataSource.class))
        .withConfiguration(AutoConfigurations.of(DocumentConfiguration.class,
            JacksonAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class))
        .run(context -> {
          assertThat(context).hasNotFailed();
          assertThat(context).hasSingleBean(DocumentTickets.class);
          assertThat(context).hasSingleBean(PrivateDocumentArchive.class);
        });
  }
}
