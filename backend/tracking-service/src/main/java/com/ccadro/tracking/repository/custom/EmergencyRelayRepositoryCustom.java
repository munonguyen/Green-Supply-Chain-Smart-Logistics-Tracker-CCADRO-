package com.ccadro.tracking.repository.custom;

import java.util.Map;

public interface EmergencyRelayRepositoryCustom {
    void enqueue(String topic, Map<String, Object> payload);
}
