package com.ccadro.payment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentOutboxRepositoryCustomImpl implements PaymentOutboxRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public int insertOutboxEvent(
            UUID outboxId,
            String aggregateType,
            UUID evidenceId,
            String eventType,
            String kafkaTopic,
            String serialized) {
        return jdbc.update(
                """
                    INSERT INTO outbox_event(
                        id, aggregate_type, aggregate_id, event_type, kafka_topic, payload_json, status, retry_count
                    ) VALUES (?, ?, ?, ?, ?, CAST(? AS JSON), 'PENDING', 0)
                    """,
                outboxId,
                aggregateType,
                evidenceId,
                eventType,
                kafkaTopic,
                serialized);
    }

    @Override
    public List<Map<String, Object>> findCompanies(String customerId) {
        return jdbc.queryForList(
                """
            SELECT company_name, tax_code, business_license_number, representative_name, representative_title, headquarters_address,
                   kyc_status, company_email
            FROM companies
            WHERE is_deleted = FALSE
              AND LOWER(company_code) = LOWER(?)
            LIMIT 1
            """,
                customerId);
    }

    @Override
    public List<Map<String, Object>> findUsers(String createdByUsername) {
        return jdbc.queryForList(
                """
            SELECT c.company_name, c.tax_code, c.business_license_number, c.representative_name, c.representative_title,
                   c.headquarters_address, c.kyc_status, c.company_email
            FROM users AS u
            JOIN companies AS c ON u.company_id = c.id
            WHERE LOWER(u.username) = LOWER(?)
              AND c.is_deleted = FALSE
            LIMIT 1
            """,
                createdByUsername);
    }
}
