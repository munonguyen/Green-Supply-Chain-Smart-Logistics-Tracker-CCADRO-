package com.ccadro.asset.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "driver_review")
public class DriverReview {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    UUID id;

    @Column(name = "driver_id", nullable = false)
    UUID driverId;

    @Column(name = "trip_id")
    UUID tripId;

    @Column(name = "author_name", nullable = false, length = 150)
    String authorName;

    @Column(name = "shipment_code", length = 50)
    String shipmentCode;

    @Column(name = "rating", nullable = false)
    Integer rating;

    @Column(name = "comment", columnDefinition = "text")
    String comment;

    @Column(name = "submitted_by", length = 100)
    String submittedBy;

    @Builder.Default
    @Column(name = "handling_status", nullable = false, length = 20)
    String handlingStatus = "OPEN";

    @Column(name = "resolution", length = 2000)
    String resolution;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    Instant createdAt = Instant.now();
}
