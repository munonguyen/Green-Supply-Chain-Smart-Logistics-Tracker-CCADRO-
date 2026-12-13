package com.ccadro.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@AutoConfiguration(
    afterName = {
      "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
      "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
      "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration"
    })
@ConditionalOnClass(JdbcTemplate.class)
@ConditionalOnBean({JdbcTemplate.class, PlatformTransactionManager.class})
public class RelayAutoConfiguration {
  @Bean
  @ConditionalOnMissingBean
  JdbcRelayQueue relayQueue(
      JdbcTemplate jdbc,
      PlatformTransactionManager manager,
      @Value("${ccadro.relay.lease-seconds:${CCADRO_RELAY_LEASE_SECONDS:120}}") int lease,
      @Value("${ccadro.relay.batch-size:${CCADRO_RELAY_BATCH_SIZE:5}}") int batch) {
    return new JdbcRelayQueue(jdbc, manager, lease, batch);
  }
}
