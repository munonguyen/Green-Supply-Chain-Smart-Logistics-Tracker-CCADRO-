package com.ccadro.payment.service;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;

import org.springframework.web.util.HtmlUtils;

import com.ccadro.payment.entity.B2bContract;

/** Frozen issue document. The internal entity snapshot remains separate from the customer PDF. */
final class ContractIssueDocument {
    private ContractIssueDocument() {}

    static byte[] render(B2bContract contract, Map<String, Object> company) {
        String rows = row("Mã hợp đồng", contract.getContractNumber())
                + row("Doanh nghiệp khách hàng", company.get("company_name"))
                + row("Mã số thuế", company.get("tax_code"))
                + row("Địa chỉ", company.get("headquarters_address"))
                + row("Đại diện đăng ký", company.get("representative_name"))
                + row("Đơn vị vận tải", contract.getProviderName())
                + row("Vận đơn", contract.getShipmentCode())
                + row("Phạm vi vận tải", contract.getCorridorScope())
                + row(
                        "Container / phương tiện",
                        text(contract.getContainerCode()) + " / " + text(contract.getLicensePlate()))
                + row(
                        "Giá trị dịch vụ (VND)",
                        contract.getContractValueVnd() == null
                                ? ""
                                : NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
                                        .format(contract.getContractValueVnd()))
                + row("Điều khoản thanh toán", contract.getPaymentTerms())
                + row("SLA đúng giờ (%)", contract.getSlaOnTimeRatePct())
                + row("Sai lệch nhiệt độ tối đa (°C)", contract.getSlaMaxTempDeviationC())
                + row("Tỷ lệ khấu trừ mỗi vi phạm SLA (%)", contract.getSlaPenaltyPctPerBreach())
                + row("Thời gian bắt đầu", contract.getEffectiveFrom())
                + row("Thời gian kết thúc", contract.getEffectiveTo())
                + row("Điều khoản bổ sung", contract.getNotes());
        return LegalContractDocumentRenderer.renderPdfBytes("<html><head><meta"
                + " charset='UTF-8'/><style>body{font-family:CCADROSans,sans-serif;font-size:11px;color:#16362d}h1{font-size:22px}table{width:100%;border-collapse:collapse}td{border-bottom:1px"
                + " solid #d6e2dd;padding:9px}"
                + "td:first-child{width:35%;font-weight:bold}p{line-height:1.6}.signature{margin-top:40px}</style></head><body><h1>"
                + ("MASTER_MSA".equals(contract.getContractType())
                        ? "Hợp đồng hợp tác chính thức"
                        : "Hợp đồng vận tải từng chuyến")
                + "</h1><p>Bản phát hành để doanh nghiệp đối chiếu và ký.</p>"
                + "<table>"
                + rows
                + "</table><p>Doanh nghiệp xác nhận nội dung và ký theo người đại diện đã được duyệt."
                + " Bản hợp đồng có chữ ký gửi lại được đối chiếu với bản phát hành và kiểm tra chữ ký"
                + " trước khi xác nhận. Các bên cần đối chiếu đầy đủ điều khoản bổ sung đính kèm.</p><p"
                + " class='signature'>Đại diện doanh nghiệp khách hàng<br/>Họ tên, chức danh, căn cứ"
                + " đại diện và chữ ký</p><p class='signature'>Đại diện đơn vị vận tải<br/>Họ tên, chức"
                + " danh và chữ ký</p></body></html>");
    }

    private static String row(String label, Object value) {
        return "<tr><td>"
                + HtmlUtils.htmlEscape(label, "UTF-8")
                + "</td><td>"
                + HtmlUtils.htmlEscape(text(value), "UTF-8")
                + "</td></tr>";
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }
}
