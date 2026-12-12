package com.verdant.vehicle;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Vehicle {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 20)
  private String plateNumber;

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal maxPayloadTons;

  @Column(nullable = false)
  private boolean active = true;
}
