package com.ccadro.chat.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

import com.ccadro.chat.dto.ApiResponse;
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
        JsonNode document = json.readTree(json.writeValueAsBytes(
                ApiResponse.success(Map.of("occurredAt", occurredAt, "label", "Vận chuyển 🚚"))));
        assertThat(document.at("/result/occurredAt").asText()).isEqualTo(occurredAt.toString());
        assertThat(document.path("code").asInt()).isEqualTo(1000);
        assertThat(document.path("result").path("label").asText()).isEqualTo("Vận chuyển 🚚");
    }
}
