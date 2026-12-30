package com.ccadro.document;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Signed capability is additionally bound to the logged-in actor and current resource ownership.
 */
public class DocumentTickets {
  private final ObjectMapper json;
  private final Clock clock;
  private final String encodedKey;
  private final long ttl;

  public DocumentTickets(ObjectMapper json, Clock clock, String key, long ttl) {
    this.json = json;
    this.clock = clock;
    this.encodedKey = key;
    this.ttl = Math.max(30, Math.min(ttl, 300));
  }

  public record Link(String ticket, long expiresAt, String sha256) {}

  public record Claims(
      String purpose, String resource, String sha256, String actor, long expiresAt) {}

  public Link issue(String purpose, String resource, byte[] bytes, String actor) {
    requireActor(actor);
    long expires = clock.instant().getEpochSecond() + ttl;
    String hash = sha256(bytes);
    try {
      String payload =
          Base64.getUrlEncoder()
              .withoutPadding()
              .encodeToString(
                  json.writeValueAsBytes(new Claims(purpose, resource, hash, actor, expires)));
      return new Link(payload + "." + sign(payload), expires, hash);
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public void verify(
      String token, String purpose, String resource, byte[] currentBytes, String actor) {
    requireActor(actor);
    if (token == null || token.length() > 2048) throw denied();
    String[] parts = token.split("\\.", -1);
    if (parts.length != 2
        || !MessageDigest.isEqual(
            sign(parts[0]).getBytes(StandardCharsets.US_ASCII),
            parts[1].getBytes(StandardCharsets.US_ASCII))) throw denied();
    try {
      Claims claims = json.readValue(Base64.getUrlDecoder().decode(parts[0]), Claims.class);
      long now = clock.instant().getEpochSecond();
      if (!Objects.equals(purpose, claims.purpose())
          || !Objects.equals(resource, claims.resource())
          || !Objects.equals(actor, claims.actor())
          || !Objects.equals(sha256(currentBytes), claims.sha256())
          || claims.expiresAt() <= now
          || claims.expiresAt() > now + 300) throw denied();
    } catch (java.io.IOException | IllegalArgumentException e) {
      throw denied();
    }
  }

  public ResponseEntity<byte[]> pdfResponse(byte[] bytes) {
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .cacheControl(CacheControl.noStore())
        .header("Pragma", "no-cache")
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=verdant-document.pdf")
        .body(bytes);
  }

  private String sign(String payload) {
    byte[] key;
    try {
      key = Base64.getDecoder().decode(encodedKey);
    } catch (IllegalArgumentException e) {
      throw unavailable();
    }
    if (key.length < 32) throw unavailable();
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.US_ASCII)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String sha256(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private void requireActor(String actor) {
    if (actor == null || actor.isBlank())
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  }

  private ResponseStatusException denied() {
    return new ResponseStatusException(
        HttpStatus.FORBIDDEN, "Đường tải không hợp lệ, đã đổi hoặc đã hết hạn");
  }

  private ResponseStatusException unavailable() {
    return new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình khóa đường tải tài liệu");
  }
}
