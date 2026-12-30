package com.ccadro.payment.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** VNPay 2.1.0: sorted, form-encoded nonempty vnp_* fields, excluding the signature fields. */
final class VnpayProtocol {
  private VnpayProtocol() {}

  static String canonical(Map<String, String> params) {
    return new TreeMap<>(params)
        .entrySet().stream()
            .filter(
                e ->
                    e.getKey().startsWith("vnp_")
                        && !e.getKey().equals("vnp_SecureHash")
                        && !e.getKey().equals("vnp_SecureHashType")
                        && e.getValue() != null
                        && !e.getValue().isEmpty())
            .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
            .collect(Collectors.joining("&"));
  }

  static String sign(Map<String, String> params, String secret) {
    try {
      Mac mac = Mac.getInstance("HmacSHA512");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
      return HexFormat.of()
          .formatHex(mac.doFinal(canonical(params).getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException("Cannot verify VNPay message", e);
    }
  }

  static boolean verified(Map<String, String> params, String secret) {
    String supplied = params.getOrDefault("vnp_SecureHash", "");
    return !secret.isBlank()
        && supplied.matches("[a-fA-F0-9]{128}")
        && MessageDigest.isEqual(
            sign(params, secret).getBytes(StandardCharsets.US_ASCII),
            supplied.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
