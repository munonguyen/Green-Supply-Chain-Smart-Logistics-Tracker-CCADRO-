package com.ccadro.tracking.repository.custom;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.messaging.EmergencyRelay;
import com.ccadro.messaging.JdbcRelayQueue;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class EmergencyRelayRepositoryCustomImpl implements EmergencyRelayRepositoryCustom {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @Override
    public void enqueue(String topic, Map<String, Object> payload) {
        EmergencyRelay.enqueue(jdbc, json, JdbcRelayQueue.Queue.TRACKING_ALERT, "tracking-service", topic, payload);
    }
}
