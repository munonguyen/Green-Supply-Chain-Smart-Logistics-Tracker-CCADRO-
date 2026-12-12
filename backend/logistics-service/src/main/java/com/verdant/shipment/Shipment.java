package com.verdant.shipment;

import com.verdant.vehicle.Vehicle;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Shipment {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Version private Long version;

  @Column(nullable = false)
  private Long customerId;

  @Column(nullable = false, length = 100)
  private String customerName;

  private Long driverId;

  @Column(length = 100)
  private String driverName;

  @ManyToOne(fetch = FetchType.LAZY)
  private Vehicle vehicle;

  @Column(nullable = false, length = 200)
  private String origin;

  @Column(nullable = false, length = 200)
  private String destination;

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal cargoWeightTons;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ShipmentStatus status = ShipmentStatus.NEW;

  @Column(nullable = false)
  private Instant createdAt = Instant.now();

  private Instant startedAt;
  private Instant deliveredAt;
  private Instant completedAt;

  @Column(length = 100)
  private String recipientName;

  @Column(precision = 12, scale = 3)
  private BigDecimal totalDistanceKm;

  @Column(precision = 12, scale = 3)
  private BigDecimal emptyDistanceKm;
}
