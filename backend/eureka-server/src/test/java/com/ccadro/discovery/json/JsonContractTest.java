package com.ccadro.discovery.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@org.springframework.boot.autoconfigure.ImportAutoConfiguration(
        org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration.class)
@JsonTest
class JsonContractTest {
    @Autowired
    ObjectMapper json;

    @Test
    void preservesUnicodeAndIso8601Dates() throws Exception {
        Instant occurredAt = Instant.parse("2026-11-19T08:30:00Z");
        JsonNode document =
                json.readTree(json.writeValueAsBytes(Map.of("occurredAt", occurredAt, "label", "Vận chuyển 🚚")));
        assertThat(document.at("/occurredAt").asText()).isEqualTo(occurredAt.toString());
        assertThat(document.path("label").asText()).isEqualTo("Vận chuyển 🚚");
    }
}
