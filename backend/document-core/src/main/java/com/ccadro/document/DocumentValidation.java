package com.ccadro.document;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;
import javax.imageio.ImageIO;
import org.apache.pdfbox.cos.*;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class DocumentValidation {
  private DocumentValidation() {}

  public static byte[] pdfBase64(String value) {
    if (value == null || value.length() > 2_666_668) throw invalid("PDF tối đa 2 MB");
    try {
      return pdf(Base64.getDecoder().decode(value));
    } catch (IllegalArgumentException e) {
      throw invalid("PDF không hợp lệ");
    }
  }

  /** Keep original bytes: rewriting a signed PDF would invalidate its digital signature. */
  public static byte[] pdf(byte[] bytes) {
    if (bytes == null
        || bytes.length < 6
        || bytes.length > 2_000_000
        || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"))
      throw invalid("PDF tối đa 2 MB");
    try (var doc = PDDocument.load(bytes)) {
      if (doc.isEncrypted() || doc.getNumberOfPages() < 1 || doc.getNumberOfPages() > 100)
        throw invalid("PDF phải có 1–100 trang và không mã hóa");
      Set<String> forbidden =
          Set.of(
              "JS",
              "JavaScript",
              "OpenAction",
              "AA",
              "EmbeddedFiles",
              "EF",
              "XFA",
              "RichMediaContent");
      Set<String> actions = Set.of("JavaScript", "Launch", "SubmitForm", "ImportData", "GoToR");
      var pending = new java.util.ArrayDeque<COSBase>();
      var seen =
          java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<COSBase, Boolean>());
      pending.add(doc.getDocumentCatalog().getCOSObject());
      while (!pending.isEmpty()) {
        COSBase value = pending.removeFirst();
        if (!seen.add(value)) continue;
        if (seen.size() > 100_000) throw invalid("Cấu trúc PDF vượt giới hạn");
        if (value instanceof COSObject object) {
          if (object.getObject() != null) pending.add(object.getObject());
        } else if (value instanceof COSArray array) {
          for (COSBase child : array) if (child != null) pending.add(child);
        } else if (value instanceof COSDictionary dictionary) {
          String action = dictionary.getNameAsString(COSName.S);
          if (dictionary.keySet().stream().map(COSName::getName).anyMatch(forbidden::contains)
              || (action != null && actions.contains(action)))
            throw invalid("PDF chứa hành động hoặc tệp nhúng không được phép");
          for (COSBase child : dictionary.getValues()) if (child != null) pending.add(child);
        }
      }
      return bytes;
    } catch (IOException e) {
      throw invalid("Không đọc được PDF");
    }
  }

  /** Bounded decoding and re-encoding removes EXIF and appended content. SVG is never accepted. */
  public static String imageDataUrl(String value) {
    if (value == null
        || value.length() > 6_666_800
        || !value.matches("(?s)^data:image/(png|jpeg);base64,.*"))
      throw invalid("Bằng chứng phải là ảnh PNG/JPEG được tải lên");
    try {
      byte[] sanitized = image(Base64.getDecoder().decode(value.substring(value.indexOf(',') + 1)));
      return "data:image/png;base64," + Base64.getEncoder().encodeToString(sanitized);
    } catch (IllegalArgumentException e) {
      throw invalid("Ảnh không hợp lệ");
    }
  }

  public static byte[] image(byte[] bytes) {
    if (bytes == null || bytes.length == 0 || bytes.length > 5_000_000)
      throw invalid("Ảnh tối đa 5 MB");
    ImageIO.setUseCache(false);
    try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw invalid("Chỉ nhận ảnh JPEG hoặc PNG");
      var reader = readers.next();
      try {
        String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
        if (!Set.of("jpeg", "jpg", "png").contains(format))
          throw invalid("Chỉ nhận ảnh JPEG hoặc PNG");
        reader.setInput(input, true, true);
        int width = reader.getWidth(0), height = reader.getHeight(0);
        if (width < 1
            || height < 1
            || width > 10000
            || height > 10000
            || (long) width * height > 20_000_000) throw invalid("Kích thước ảnh vượt giới hạn");
        var image = reader.read(0);
        var output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output) || output.size() > 5_000_000)
          throw invalid("Không thể chuẩn hóa ảnh trong giới hạn 5 MB");
        return output.toByteArray();
      } finally {
        reader.dispose();
      }
    } catch (IOException e) {
      throw invalid("Không đọc được ảnh");
    }
  }

  private static ResponseStatusException invalid(String reason) {
    return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, reason);
  }
}
