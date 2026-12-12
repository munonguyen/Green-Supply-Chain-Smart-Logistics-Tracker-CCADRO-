package com.verdant.fuel;

import com.verdant.shared.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FuelService {
  private final FuelRepository entries;
  private final ServiceClient client;

  @Value("${services.logistics}")
  private String logistics;

  public Summary summary(Long shipmentId, Authentication auth) {
    context(shipmentId, Actor.from(auth));
    return entries
        .findFirstByShipmentIdOrderByRevisionDesc(shipmentId)
        .map(this::summary)
        .orElse(new Summary("MISSING", null, FuelMath.SCOPE, null, null, null));
  }

  public List<View> history(Long shipmentId, Authentication auth) {
    context(shipmentId, Actor.from(auth));
    return entries.findByShipmentIdOrderByRevisionDesc(shipmentId).stream()
        .map(this::view)
        .toList();
  }

  @Transactional
  public View submit(Long shipmentId, Submit data, Authentication auth) {
    var user = Actor.from(auth);
    var shipment = context(shipmentId, user);
    if (!"COMPLETED".equals(shipment.status()))
      throw error(HttpStatus.CONFLICT, "Kết thúc toàn bộ chuyến trước khi nộp nhiên liệu");
    if (!data.wholeTripConfirmed())
      throw error(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "Cần đối chiếu nhiên liệu cho toàn bộ chu kỳ, kể cả chạy rỗng");
    BigDecimal consumed;
    try {
      consumed =
          FuelMath.consumed(
              data.openingLiters(),
              data.refilledLiters(),
              data.closingLiters(),
              data.removedLiters());
    } catch (IllegalArgumentException e) {
      throw error(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }
    // Existing revisions serialize on their latest row; the unique key guards first-submit races.
    entries.findTopByShipmentIdOrderByRevisionDesc(shipmentId);
    var entry = new FuelEntry();
    entry.setShipmentId(shipmentId);
    entry.setRevision(entries.maxRevision(shipmentId) + 1);
    entry.setCustomerId(shipment.customerId());
    entry.setCustomerName(shipment.customerName());
    entry.setOrigin(shipment.origin());
    entry.setDestination(shipment.destination());
    entry.setPlateNumber(shipment.plateNumber());
    entry.setOpeningLiters(data.openingLiters());
    entry.setRefilledLiters(data.refilledLiters());
    entry.setClosingLiters(data.closingLiters());
    entry.setRemovedLiters(data.removedLiters());
    entry.setConsumedLiters(consumed);
    entry.setEvidenceReference(data.evidenceReference().strip());
    entry.setSubmittedById(user.id());
    entry.setSubmittedByName(user.displayName());
    return view(entries.saveAndFlush(entry));
  }

  @Transactional
  public View review(Long id, Review data, Authentication auth) {
    var entry =
        entries
            .lockById(id)
            .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy bản khai nhiên liệu"));
    var latest =
        entries.findFirstByShipmentIdOrderByRevisionDesc(entry.getShipmentId()).orElseThrow();
    if (!latest.getId().equals(id) || entry.getStatus() != FuelStatus.SUBMITTED)
      throw error(HttpStatus.CONFLICT, "Chỉ duyệt bản mới nhất đang chờ");
    var reviewer = Actor.from(auth);
    if (entry.getSubmittedById().equals(reviewer.id()))
      throw error(HttpStatus.FORBIDDEN, "Người nộp không được tự duyệt");
    entry.setReviewedById(reviewer.id());
    entry.setReviewedByName(reviewer.displayName());
    entry.setReviewedAt(Instant.now());
    entry.setReviewNote(data.note().strip());
    entry.setStatus(data.approve() ? FuelStatus.APPROVED : FuelStatus.REJECTED);
    if (data.approve()) {
      entry.setFactorKgPerLiter(FuelMath.KG_PER_LITER);
      entry.setFactorVersion(FuelMath.VERSION);
      entry.setFactorSource(FuelMath.SOURCE);
      entry.setCo2Kg(FuelMath.co2(entry.getConsumedLiters()));
    }
    return view(entry);
  }

  public List<ReportRow> report() {
    return entries.findCurrentByStatus(FuelStatus.APPROVED).stream()
        .map(
            e ->
                new ReportRow(
                    e.getShipmentId(),
                    e.getCustomerName(),
                    e.getOrigin(),
                    e.getDestination(),
                    e.getPlateNumber(),
                    e.getConsumedLiters(),
                    e.getCo2Kg(),
                    e.getRevision(),
                    e.getFactorKgPerLiter(),
                    e.getFactorVersion(),
                    e.getFactorSource()))
        .toList();
  }

  private Contracts.Shipment context(Long id, Actor user) {
    var shipment =
        client.internalGet(
            logistics, "logistics", "/internal/shipments/" + id, Contracts.Shipment.class);
    if (user.role() == Role.CUSTOMER && !Objects.equals(shipment.customerId(), user.id())
        || user.role() == Role.DRIVER && !Objects.equals(shipment.driverId(), user.id()))
      throw error(HttpStatus.FORBIDDEN, "Chỉ xem dữ liệu đơn/chuyến được giao");
    return shipment;
  }

  private Summary summary(FuelEntry e) {
    return new Summary(
        e.getStatus().name(),
        e.getStatus() == FuelStatus.APPROVED ? e.getCo2Kg() : null,
        FuelMath.SCOPE,
        e.getFactorKgPerLiter(),
        e.getFactorVersion(),
        e.getFactorSource());
  }

  private View view(FuelEntry e) {
    return new View(
        e.getId(),
        e.getRevision(),
        e.getOpeningLiters(),
        e.getRefilledLiters(),
        e.getClosingLiters(),
        e.getRemovedLiters(),
        e.getConsumedLiters(),
        e.getEvidenceReference(),
        e.getStatus(),
        e.getSubmittedByName(),
        e.getSubmittedAt(),
        e.getReviewedByName(),
        e.getReviewedAt(),
        e.getReviewNote(),
        summary(e));
  }

  private ResponseStatusException error(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }

  public record Submit(
      @NotNull @PositiveOrZero @DecimalMax("10000") @Digits(integer = 5, fraction = 3)
          BigDecimal openingLiters,
      @NotNull @PositiveOrZero @DecimalMax("10000") @Digits(integer = 5, fraction = 3)
          BigDecimal refilledLiters,
      @NotNull @PositiveOrZero @DecimalMax("10000") @Digits(integer = 5, fraction = 3)
          BigDecimal closingLiters,
      @NotNull @PositiveOrZero @DecimalMax("10000") @Digits(integer = 5, fraction = 3)
          BigDecimal removedLiters,
      @NotBlank @Size(min = 10, max = 500) String evidenceReference,
      boolean wholeTripConfirmed) {}

  public record Review(boolean approve, @NotBlank @Size(min = 5, max = 500) String note) {}

  public record Summary(
      String status,
      BigDecimal co2Kg,
      String scope,
      BigDecimal factorKgPerLiter,
      String factorVersion,
      String factorSource) {}

  public record View(
      Long id,
      int revision,
      BigDecimal openingLiters,
      BigDecimal refilledLiters,
      BigDecimal closingLiters,
      BigDecimal removedLiters,
      BigDecimal consumedLiters,
      String evidenceReference,
      FuelStatus status,
      String submittedBy,
      Instant submittedAt,
      String reviewedBy,
      Instant reviewedAt,
      String reviewNote,
      Summary carbon) {}

  public record ReportRow(
      Long shipmentId,
      String customerName,
      String origin,
      String destination,
      String plateNumber,
      BigDecimal consumedLiters,
      BigDecimal co2Kg,
      int revision,
      BigDecimal factorKgPerLiter,
      String factorVersion,
      String factorSource) {}
}
