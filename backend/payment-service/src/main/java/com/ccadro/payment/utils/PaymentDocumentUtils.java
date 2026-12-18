package com.ccadro.payment.utils;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

public final class PaymentDocumentUtils {
    private PaymentDocumentUtils() {}

    public static String row(String label, Object value) {
        return "<tr><th>" + safe(label) + "</th><td>" + safe(value) + "</td></tr>";
    }

    public static String safe(Object value) {
        return HtmlUtils.htmlEscape(value == null || value.toString().isBlank() ? "Chưa ghi nhận" : value.toString());
    }

    public static String money(Long value) {
        return value == null
                ? "Chưa ghi nhận"
                : NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
                                .format(value) + " VND";
    }

    public static String time(Instant value) {
        return value == null
                ? "Chưa ghi nhận"
                : DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss")
                        .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
                        .format(value);
    }
}
