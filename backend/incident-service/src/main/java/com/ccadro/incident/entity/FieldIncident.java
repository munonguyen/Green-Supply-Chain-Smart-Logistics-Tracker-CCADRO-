package com.ccadro.incident.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

import org.locationtech.jts.geom.Point;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "field_incident")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FieldIncident {
    @com.fasterxml.jackson.annotation.JsonIgnore
    @jakarta.persistence.Column(name = "search_document", insertable = false, updatable = false)
    private String searchDocument;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    UUID id;

    @Column(name = "incident_code", nullable = false, unique = true, length = 50)
    String incidentCode;

    @Column(name = "trip_id")
    UUID tripId;

    @Column(name = "driver_id", nullable = false)
    UUID driverId;

    @Column(name = "incident_type", nullable = false, length = 50)
    String incidentType;

    @Column(name = "severity", nullable = false, length = 20)
    String severity = "MODERATE";

    @Column(name = "incident_location", columnDefinition = "GEOMETRY")
    Point incidentLocation;

    public Double getLatitude() {
        return incidentLocation != null ? incidentLocation.getY() : null;
    }

    public Double getLongitude() {
        return incidentLocation != null ? incidentLocation.getX() : null;
    }

    @Column(name = "description", nullable = false, columnDefinition = "text")
    String description;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "evidence_urls", columnDefinition = "json")
    String evidenceUrls = "[]";

    @Column(name = "status", nullable = false, length = 30)
    String status = "PENDING_REVIEW";

    @Column(name = "reported_at", nullable = false)
    Instant reportedAt = Instant.now();

    @Column(name = "is_deleted", nullable = false)
    Boolean isDeleted = false;

    @Column(name = "deleted_at")
    Instant deletedAt;

    @Column(name = "deleted_by", length = 60)
    String deletedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    Instant createdAt = Instant.now();
}
