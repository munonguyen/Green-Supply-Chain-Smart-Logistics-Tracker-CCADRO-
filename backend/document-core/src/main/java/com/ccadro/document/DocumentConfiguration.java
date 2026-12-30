package com.ccadro.document;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@AutoConfiguration(
    after = {
      org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration
          .class,
      org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration.class,
      org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration.class
    })
@EnableScheduling
public class DocumentConfiguration {
  @Bean
  @ConditionalOnMissingBean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnBean({
    org.springframework.jdbc.core.JdbcTemplate.class,
    org.springframework.transaction.PlatformTransactionManager.class
  })
  PrivateDocumentArchive privateDocumentArchive(
      org.springframework.jdbc.core.JdbcTemplate jdbc,
      org.springframework.transaction.PlatformTransactionManager manager,
      @Value("${ccadro.documents.archive-provider:${DOCUMENT_ARCHIVE_PROVIDER:database}}")
          String provider,
      @Value("${CLOUDINARY_CLOUD_NAME:}") String name,
      @Value("${CLOUDINARY_API_KEY:}") String key,
      @Value("${CLOUDINARY_API_SECRET:}") String secret) {
    com.cloudinary.Cloudinary cloud = null;
    if ("cloudinary".equals(provider)) {
      if (name.isBlank() || key.isBlank() || secret.isBlank())
        throw new IllegalStateException(
            "Cloudinary credentials are required for cloudinary archive mode");
      cloud =
          new com.cloudinary.Cloudinary(
              java.util.Map.of(
                  "cloud_name", name, "api_key", key, "api_secret", secret, "secure", true));
    } else if (!"database".equals(provider))
      throw new IllegalArgumentException("Unknown document archive provider");
    return new PrivateDocumentArchive(
        jdbc, new org.springframework.transaction.support.TransactionTemplate(manager), cloud);
  }

  @Bean
  @ConditionalOnMissingBean
  DocumentTickets documentTickets(
      ObjectMapper json,
      @Value("${ccadro.documents.signing-key:${DOCUMENT_SIGNING_KEY:}}") String key,
      @Value("${ccadro.documents.ttl-seconds:120}") long ttl) {
    return new DocumentTickets(json, Clock.systemUTC(), key, ttl);
  }
}
