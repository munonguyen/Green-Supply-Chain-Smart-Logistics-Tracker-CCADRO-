package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RelayRecoveryRepositoryCustomImpl implements RelayRecoveryRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findOutboxEvent() {
        return jdbc.queryForList("SELECT id,aggregate_type,event_type,status,retry_count,last_error,created_at FROM"
                + " outbox_event WHERE aggregate_type IN"
                + " ('DISPATCH_ORDER','TRACKING_ALERT','INCIDENT_ALERT') AND status='FAILED_DLQ'"
                + " ORDER BY created_at,id LIMIT 50");
    }

    @Override
    public int insertRelayRetryAudit(String id, String eventId, String kind, String username, String reason) {
        return jdbc.update(
                "INSERT INTO relay_retry_audit(id,event_id,queue_name,actor,reason)" + " VALUES(?,?,?,?,?)",
                id,
                eventId,
                kind,
                username,
                reason);
    }
}
