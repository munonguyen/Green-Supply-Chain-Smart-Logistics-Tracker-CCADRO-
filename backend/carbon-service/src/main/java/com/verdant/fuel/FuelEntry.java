package com.verdant.fuel;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"shipment_id", "revision"}))
public class FuelEntry {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long shipmentId;

  @Column(nullable = false)
  private Long customerId;

  @Column(nullable = false, length = 100)
  private String customerName;

  @Column(nullable = false, length = 200)
  private String origin;

  @Column(nullable = false, length = 200)
  private String destination;

  @Column(nullable = false, length = 20)
  private String plateNumber;

  @Column(nullable = false)
  private int revision;

  @Column(nullable = false, precision = 12, scale = 3)
  private BigDecimal openingLiters;

  @Column(nullable = false, precision = 12, scale = 3)
  private BigDecimal refilledLiters;

  @Column(nullable = false, precision = 12, scale = 3)
  private BigDecimal closingLiters;

  @Column(nullable = false, precision = 12, scale = 3)
  private BigDecimal removedLiters;

  @Column(nullable = false, precision = 12, scale = 3)
  private BigDecimal consumedLiters;

  @Column(nullable = false, length = 500)
  private String evidenceReference;

  @Column(nullable = false)
  private Long submittedById;

  @Column(nullable = false, length = 100)
  private String submittedByName;

  @Column(nullable = false)
  private Instant submittedAt = Instant.now();

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private FuelStatus status = FuelStatus.SUBMITTED;

  private Long reviewedById;

  @Column(length = 100)
  private String reviewedByName;

  private Instant reviewedAt;

  @Column(length = 500)
  private String reviewNote;

  @Column(precision = 16, scale = 10)
  private BigDecimal factorKgPerLiter;

  @Column(length = 100)
  private String factorVersion;

  @Column(length = 500)
  private String factorSource;

  @Column(precision = 14, scale = 3)
  private BigDecimal co2Kg;
}
