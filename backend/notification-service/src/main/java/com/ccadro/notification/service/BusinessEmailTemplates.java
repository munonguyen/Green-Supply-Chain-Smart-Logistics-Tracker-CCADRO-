package com.ccadro.notification.service;

import java.util.Set;

import org.springframework.web.util.HtmlUtils;

import com.ccadro.notification.configuration.EmailProperties;
import com.ccadro.notification.dto.request.SendEmailRequest;
import com.fasterxml.jackson.databind.JsonNode;

final class BusinessEmailTemplates {
    private static final Set<String> TYPES = Set.of(
            "COMPANY_APPLICATION_RECEIVED",
            "COMPANY_APPLICATION_APPROVED",
            "COMPANY_APPLICATION_REJECTED",
            "CONTRACT_SIGNED_COPY_RECEIVED",
            "CONTRACT_APPROVED",
            "CONTRACT_REJECTED");

    private BusinessEmailTemplates() {}

    static boolean supports(String type) {
        return TYPES.contains(type);
    }

    static SendEmailRequest render(JsonNode event, EmailProperties properties, String portal) {
        String type = event.path("eventType").asText();
        String reference = event.path("reference").asText();
        JsonNode data = event.path("data");
        String kind = "MASTER_MSA".equals(data.path("contractType").asText())
                ? "hợp đồng hợp tác chính thức"
                : "hợp đồng vận tải từng chuyến";
        String subject;
        String message;
        switch (type) {
            case "COMPANY_APPLICATION_RECEIVED" -> {
                subject = "Đã tiếp nhận đăng ký doanh nghiệp";
                message = "Hệ thống đã nhận đăng ký doanh nghiệp "
                        + escape(data.path("companyName").asText())
                        + ". Hồ sơ đang chờ xác minh đăng ký kinh doanh, thẩm quyền đại diện và liên hệ"
                        + " doanh nghiệp.";
            }
            case "COMPANY_APPLICATION_APPROVED" -> {
                subject = "Hồ sơ đăng ký doanh nghiệp đã được duyệt";
                message = "Hồ sơ doanh nghiệp "
                        + escape(data.path("companyName").asText())
                        + " đã được người phụ trách xét duyệt. Quý doanh nghiệp tiếp tục xác nhận hợp đồng"
                        + " hợp tác chính thức trước khi làm việc theo từng chuyến.";
            }
            case "COMPANY_APPLICATION_REJECTED" -> {
                subject = "Đăng ký doanh nghiệp cần bổ sung";
                message = "Hồ sơ đăng ký doanh nghiệp cần bổ sung theo hướng dẫn của người phụ trách.";
            }
            case "CONTRACT_SIGNED_COPY_RECEIVED" -> {
                subject = "Đã nhận bản " + kind + " có chữ ký";
                message = "Hệ thống đã nhận bản "
                        + kind
                        + " "
                        + escape(reference)
                        + " mà Quý doanh nghiệp gửi lại. Nội dung và chữ ký đang chờ kiểm tra trước khi xác"
                        + " nhận.";
            }
            case "CONTRACT_APPROVED" -> {
                subject = "Đã xác nhận bản " + kind + " gửi lại";
                message = "Bản "
                        + kind
                        + " "
                        + escape(reference)
                        + " đã được người phụ trách kiểm tra và xác nhận. "
                        + ("MASTER_MSA".equals(data.path("contractType").asText())
                                ? "Thời điểm hợp tác có hiệu lực thực hiện theo hợp đồng đã xác nhận."
                                : "Quý doanh nghiệp có thể mở hóa đơn và tiếp tục thanh toán qua PayOS tại cổng"
                                        + " khách hàng.");
            }
            case "CONTRACT_REJECTED" -> {
                subject = "Cần gửi lại " + kind;
                message = "Bản "
                        + kind
                        + " "
                        + escape(reference)
                        + " cần được ký hoặc gửi lại theo yêu cầu của người phụ trách.";
            }
            default -> throw new IllegalArgumentException("Unsupported business email event");
        }
        String reason = data.path("reason").asText("");
        String html = "<html><body"
                + " style='margin:0;background:#f3f7f5;font-family:Arial,sans-serif;color:#153e32'><main"
                + " style='max-width:620px;margin:32px"
                + " auto;background:white;padding:32px;border-radius:16px'><p"
                + " style='font-weight:bold;color:#087f5b'>"
                + escape(properties.getSenderName())
                + "</p><h1 style='font-size:22px'>"
                + escape(subject)
                + "</h1><p>Kính gửi Quý doanh nghiệp,</p><p style='line-height:1.7'>"
                + message
                + "</p>"
                + (reason.isBlank()
                        ? ""
                        : "<p style='line-height:1.7;white-space:pre-wrap'><strong>Nội dung cần xử"
                                + " lý</strong><br/>"
                                + escape(reason)
                                + "</p>")
                + "<p>Mã tham chiếu "
                + escape(reference)
                + "</p><p><a style='display:inline-block;background:#087f5b;color:white;padding:12px"
                + " 18px;border-radius:8px;text-decoration:none' href='"
                + escape(portal)
                + "'>Mở cổng khách hàng</a></p><p style='font-size:12px;color:#64748b'>Vui lòng theo"
                + " dõi trạng thái và thực hiện thao tác trong tài khoản doanh"
                + " nghiệp.</p></main></body></html>";
        var request = new SendEmailRequest();
        request.setToEmail(event.path("recipientEmail").asText());
        request.setSubject(subject);
        request.setHtmlContent(html);
        request.setIdempotencyKey(event.path("id").asText());
        request.setCategory("BUSINESS_WORKFLOW");
        request.setReferenceCode(reference);
        return request;
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
