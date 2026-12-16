package com.ccadro.payment.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import com.ccadro.payment.entity.B2bContract;

class ContractIssueDocumentTest {
    @Test
    void rendersVietnameseAndEscapedCompanyNamesAsReadablePdf() throws Exception {
        var contract = B2bContract.builder()
                .contractNumber("HD-QA-001")
                .customerName("Công ty vận tải")
                .contractValueVnd(100000L)
                .notes("Hàng hóa <đông lạnh> & giao nhận")
                .build();
        byte[] bytes = ContractIssueDocument.render(
                contract,
                Map.of(
                        "company_name",
                        "Doanh nghiệp Hòa Bình & Đối tác",
                        "tax_code",
                        "QA-ONLY",
                        "headquarters_address",
                        "Đường Nguyễn Trãi, Thành phố Hồ Chí Minh",
                        "representative_name",
                        "Nguyễn Đại Diện"));
        try (var pdf = PDDocument.load(bytes)) {
            assertTrue(pdf.getNumberOfPages() > 0);
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("HD-QA-001"));
            assertTrue(text.contains("Hợp đồng vận tải từng chuyến"));
            assertTrue(text.contains("Hòa Bình & Đối tác"));
            assertTrue(text.contains("Hàng hóa <đông lạnh> & giao nhận"));
        }
    }
}
