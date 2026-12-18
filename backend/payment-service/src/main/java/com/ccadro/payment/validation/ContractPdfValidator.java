package com.ccadro.payment.validation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ContractPdfValidator {
    public byte[] decode(String value) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(value);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tệp PDF không hợp lệ");
        }
        require(
                bytes.length > 5
                        && bytes.length <= 2_000_000
                        && new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"),
                "Chỉ nhận PDF tối đa 2 MB");
        try (var document = PDDocument.load(bytes)) {
            require(!document.isEncrypted() && document.getNumberOfPages() > 0, "PDF không được mã hóa");
            for (var object : document.getDocument().getObjects()) {
                if (object.getObject() instanceof COSDictionary dictionary) {
                    require(
                            !dictionary.containsKey(COSName.JS)
                                    && !dictionary.containsKey(COSName.JAVA_SCRIPT)
                                    && !dictionary.containsKey(COSName.OPEN_ACTION)
                                    && !dictionary.containsKey(COSName.EMBEDDED_FILES),
                            "PDF chứa hành động hoặc tệp nhúng, cần nộp tài liệu an toàn");
                }
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không đọc được PDF");
        }
        return bytes;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
