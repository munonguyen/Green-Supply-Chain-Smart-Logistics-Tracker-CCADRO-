package com.ccadro.payment.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Comparison signals assist review of the returned copy; digital signature presence is a separate
 * signal.
 */
final class ContractReturnChecks {
    private ContractReturnChecks() {}

    static String textCheck(byte[] original, byte[] returned) {
        try (var issued = PDDocument.load(original);
                var signed = PDDocument.load(returned)) {
            var reader = new PDFTextStripper();
            String expected = normalize(reader.getText(issued)), actual = normalize(reader.getText(signed));
            if (expected.isBlank() || actual.isBlank()) return "MANUAL_COMPARISON_REQUIRED";
            return expected.equals(actual) && issued.getNumberOfPages() == signed.getNumberOfPages()
                    ? "TEXT_MATCH"
                    : "MANUAL_COMPARISON_REQUIRED";
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot compare contract PDFs", e);
        }
    }

    static boolean hasSignature(byte[] bytes) {
        try (var document = PDDocument.load(bytes)) {
            return !document.getSignatureDictionaries().isEmpty();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read contract signature fields", e);
        }
    }

    private static String normalize(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
                .replaceAll("\\s+", "");
    }
}
