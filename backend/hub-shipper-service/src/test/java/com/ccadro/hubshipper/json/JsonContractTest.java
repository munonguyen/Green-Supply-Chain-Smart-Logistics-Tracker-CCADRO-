package com.ccadro.hubshipper.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

import com.ccadro.hubshipper.dto.ApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@org.springframework.boot.autoconfigure.ImportAutoConfiguration(
        org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration.class)
@JsonTest
class JsonContractTest {
    @Autowired
    ObjectMapper json;

    @Test
    void workspaceDoesNotRevealReceiverOtpSecret() throws Exception {
        var item = com.ccadro.hubshipper.entity.ContainerCargoManifestItem.builder()
                .recipientOtpCode("6824")
                .build();
        var data = json.readTree(json.writeValueAsBytes(item));
        assertThat(data.has("recipientOtpCode")).isFalse();
        assertThat(data.path("requiresRecipientOtp").asBoolean()).isTrue();
    }

    @Test
    void preservesUnicodeAndIso8601Dates() throws Exception {
        Instant occurredAt = Instant.parse("2026-11-19T08:30:00Z");
        JsonNode document = json.readTree(json.writeValueAsBytes(ApiResponse.<Map<String, Object>>builder()
                .code(1000)
                .data(Map.of("occurredAt", occurredAt, "label", "Vận chuyển 🚚"))
                .build()));
        assertThat(document.at("/data/occurredAt").asText()).isEqualTo(occurredAt.toString());
        assertThat(document.path("code").asInt()).isEqualTo(1000);
        assertThat(document.path("data").path("label").asText()).isEqualTo("Vận chuyển 🚚");
        assertThat(document.path("timestamp").isTextual()).isTrue();
    }

    @Test
    void omitsNullResultFromErrorEnvelope() throws Exception {
        JsonNode document = json.readTree(json.writeValueAsBytes(
                ApiResponse.builder().code(1002).message("Không có quyền").build()));
        assertThat(document.has("data")).isFalse();
        assertThat(document.path("code").asInt()).isEqualTo(1002);
    }
}
