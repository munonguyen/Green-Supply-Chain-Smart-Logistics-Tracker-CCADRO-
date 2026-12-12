package com.verdant.shared;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ServiceClient {
  private final ServiceJwt jwt;
  private final RestClient http;

  public ServiceClient(ServiceJwt jwt) {
    this.jwt = jwt;
    var factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    factory.setReadTimeout(Duration.ofSeconds(4));
    http = RestClient.builder().requestFactory(factory).build();
  }

  public <T> T internalGet(String base, String target, String path, Class<T> type) {
    try {
      return http.get()
          .uri(base + path)
          .headers(h -> h.setBearerAuth(jwt.internal(target)))
          .retrieve()
          .body(type);
    } catch (HttpClientErrorException.NotFound e) {
      throw new ResponseStatusException(
          HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu tại service liên quan");
    } catch (RestClientException e) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Service liên quan chưa sẵn sàng. Thử lại sau.");
    }
  }

  public ResponseEntity<byte[]> proxy(
      String base,
      String target,
      String path,
      HttpMethod method,
      MediaType contentType,
      byte[] body,
      Actor actor) {
    try {
      var request =
          http.method(method)
              .uri(base + path)
              .headers(h -> h.setBearerAuth(jwt.user(actor, target)));
      if (contentType != null) request.contentType(contentType);
      if (body.length > 0) request.body(body);
      return request.exchange(
          (sent, response) -> {
            var headers = new HttpHeaders();
            if (response.getHeaders().getContentType() != null)
              headers.setContentType(response.getHeaders().getContentType());
            return new ResponseEntity<>(
                response.getBody().readAllBytes(), headers, response.getStatusCode());
          });
    } catch (RestClientException e) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Service nghiệp vụ chưa sẵn sàng. Chưa tự gửi lại thao tác.");
    }
  }
}
