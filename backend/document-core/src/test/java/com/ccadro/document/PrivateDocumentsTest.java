package com.ccadro.document;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.*;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class PrivateDocumentsTest {
  final String key = Base64.getEncoder().encodeToString(new byte[32]); // Isolated test key only.
  final Instant now = Instant.parse("2026-12-01T00:00:00Z");

  DocumentTickets tickets(Instant time) {
    return new DocumentTickets(new ObjectMapper(), Clock.fixed(time, ZoneOffset.UTC), key, 120);
  }

  @Test
  void ticketBindsActorResourcePurposeAndImmutableContent() {
    byte[] content = "original signed content".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    var signer = tickets(now);
    var link = signer.issue("CONTRACT_SIGNED", "C-1", content, "alice");
    assertDoesNotThrow(
        () -> signer.verify(link.ticket(), "CONTRACT_SIGNED", "C-1", content, "alice"));
    assertThrows(
        ResponseStatusException.class,
        () -> signer.verify(link.ticket(), "CONTRACT_SIGNED", "C-1", content, "bob"));
    assertThrows(
        ResponseStatusException.class,
        () -> signer.verify(link.ticket(), "KYC", "C-1", content, "alice"));
    assertThrows(
        ResponseStatusException.class,
        () -> signer.verify(link.ticket(), "CONTRACT_SIGNED", "C-2", content, "alice"));
    assertThrows(
        ResponseStatusException.class,
        () -> signer.verify(link.ticket(), "CONTRACT_SIGNED", "C-1", new byte[] {1}, "alice"));
    assertThrows(
        ResponseStatusException.class,
        () -> signer.verify(link.ticket() + "x", "CONTRACT_SIGNED", "C-1", content, "alice"));
    assertThrows(
        ResponseStatusException.class,
        () ->
            tickets(now.plusSeconds(120))
                .verify(link.ticket(), "CONTRACT_SIGNED", "C-1", content, "alice"));
    assertEquals("no-store", signer.pdfResponse(content).getHeaders().getFirst("Cache-Control"));
  }

  @Test
  void missingOrShortSigningKeyFailsClosed() {
    var signer = new DocumentTickets(new ObjectMapper(), Clock.systemUTC(), "", 120);
    assertEquals(
        503,
        assertThrows(
                ResponseStatusException.class,
                () -> signer.issue("KYC", "1", new byte[] {1}, "alice"))
            .getStatusCode()
            .value());
  }

  @Test
  void realPdfValidationPreservesBytesButRejectsActionsAndFakeHeaders() throws Exception {
    try (var document = new PDDocument()) {
      document.addPage(new PDPage());
      var output = new ByteArrayOutputStream();
      document.save(output);
      byte[] safe = output.toByteArray();
      assertSame(safe, DocumentValidation.pdf(safe));
      document.getDocumentCatalog().setOpenAction(new PDActionJavaScript("app.alert('unsafe')"));
      output.reset();
      document.save(output);
      assertThrows(
          ResponseStatusException.class, () -> DocumentValidation.pdf(output.toByteArray()));
    }
    assertThrows(
        ResponseStatusException.class, () -> DocumentValidation.pdf("%PDF-fake".getBytes()));
    assertThrows(ResponseStatusException.class, () -> DocumentValidation.pdfBase64("not base64!"));
  }

  @Test
  void imagesAreDecodedAndReencodedAndSvgCannotPassAsPng() throws Exception {
    var image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    output.write("appended executable content".getBytes());
    byte[] sanitized = DocumentValidation.image(output.toByteArray());
    assertEquals(3, ImageIO.read(new java.io.ByteArrayInputStream(sanitized)).getWidth());
    assertFalse(
        new String(sanitized, java.nio.charset.StandardCharsets.ISO_8859_1)
            .contains("appended executable"));
    assertThrows(
        ResponseStatusException.class,
        () -> DocumentValidation.image("<svg onload='alert(1)'/>".getBytes()));
    assertThrows(
        ResponseStatusException.class, () -> DocumentValidation.image(new byte[5_000_001]));
  }
}
