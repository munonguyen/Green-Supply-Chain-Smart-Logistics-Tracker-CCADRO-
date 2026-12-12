package com.verdant.auth;

import com.verdant.shared.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** A small fixed-route gateway, not an open proxy. No business-write retries. */
@RestController
@RequiredArgsConstructor
public class ProxyController {
  private final AccountService accounts;
  private final ServiceClient client;

  @Value("${services.logistics}")
  private String logistics;

  @Value("${services.carbon}")
  private String carbon;

  @RequestMapping({
    "/api/vehicles",
    "/api/vehicles/**",
    "/api/shipments",
    "/api/shipments/**",
    "/api/fuel/**",
    "/api/reports/**"
  })
  public ResponseEntity<byte[]> proxy(HttpServletRequest request, Authentication authentication)
      throws IOException {
    byte[] body = request.getInputStream().readNBytes(65537);
    if (body.length > 65536)
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Yêu cầu vượt 64 KiB");
    var account = accounts.current(authentication);
    var actor =
        new Actor(
            account.getId(), account.getUsername(), account.getDisplayName(), account.getRole());
    String path = request.getRequestURI();
    boolean fuel =
        path.matches("/api/shipments/[0-9]+/(fuel|carbon)")
            || path.startsWith("/api/fuel/")
            || path.startsWith("/api/reports/");
    if (request.getQueryString() != null) path += "?" + request.getQueryString();
    var contentType =
        request.getContentType() == null
            ? null
            : MediaType.parseMediaType(request.getContentType());
    return client.proxy(
        fuel ? carbon : logistics,
        fuel ? "carbon" : "logistics",
        path,
        HttpMethod.valueOf(request.getMethod()),
        contentType,
        body,
        actor);
  }
}
