package com.ccadro.carbon.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

/** Complete before writing FK-bound POD rows; Tracking must acquire the trip lock itself. */
@Component
public class TripCompletion {
  private final RestClient client;

  public TripCompletion(
      RestClient.Builder builder,
      @Value("${services.tracking.url:http://localhost:8084}") String url) {
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(3000);
    factory.setReadTimeout(5000);
    client = builder.baseUrl(url).requestFactory(factory).build();
  }

  public void complete(UUID id) {
    try {
      JsonNode response =
          client
              .put()
              .uri("/api/v1/tracking/trips/{id}/complete", id)
              .retrieve()
              .body(JsonNode.class);
      if (response != null
          && response.path("code").asInt() == 1000
          && id.toString().equals(response.path("result").path("id").asText())
          && "COMPLETED".equals(response.path("result").path("status").asText())) return;
    } catch (org.springframework.web.client.RestClientException error) {
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY, "Chưa xác nhận được hoàn tất chuyến; vui lòng thử lại", error);
    }
    throw new ResponseStatusException(
        HttpStatus.BAD_GATEWAY, "Tracking chưa xác nhận hoàn tất chuyến");
  }
}
