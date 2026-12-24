package com.ccadro.observability;

import java.util.regex.Pattern;

/** Bounded, best-effort redaction. Callers must never log arbitrary bodies or documents. */
final class LogSanitizer {
  private static final int MAX_MESSAGE = 8192;
  private static final Pattern DOCUMENT = Pattern.compile(
      "(?is).*(contractPdfBase64|receiptPdfBase64|snapshotJson|snapshot_json|htmlContent|html_content|signed_pdf|authority_pdf|contract_pdf|receipt_pdf|requestBody|responseBody).*" );
  private static final Pattern SECRET = Pattern.compile(
      "(?i)([\"']?(?:password|api[-_]?key|checksum[-_]?key|authorization|token|credential|client[-_]?secret|cookie|set[-_]?cookie|session[-_]?id|access[-_]?token|refresh[-_]?token|lookup[-_]?pin|ticket|national[-_]?id|cccd|phone(?:[-_]?number)?|license[-_]?number)[\"']?\\s*[:=]\\s*)(\"(?:\\\\.|[^\"\\\\])*\"|'[^']*'|[^,;\\s}]+)");
  private static final Pattern EMAIL = Pattern.compile("(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

  private LogSanitizer() {}

  static String text(String value) {
    if (value == null) return "";
    // Reject before regex evaluation: a long unbroken value must not cause quadratic scans.
    if (value.length() > MAX_MESSAGE) return "event=log.message.suppressed reason=oversize";
    if (DOCUMENT.matcher(value).matches())
      return "event=log.payload.suppressed reason=sensitive_document_payload";
    String clean = value
        .replaceAll("\\?[^\\s\"<>]+", "?[REDACTED]")
        .replaceAll("(?i)(cookie|set-cookie)\\s*[:=][^\\r\\n]+", "$1=[REDACTED]")
        .replaceAll("(?i)Bearer\\s+[A-Za-z0-9._~+/-]+=*", "Bearer [REDACTED]");
    clean = EMAIL.matcher(SECRET.matcher(clean).replaceAll("$1[REDACTED]")).replaceAll("[EMAIL]");
    return clean.length() <= MAX_MESSAGE ? clean : clean.substring(0, MAX_MESSAGE) + " [TRUNCATED]";
  }
}
