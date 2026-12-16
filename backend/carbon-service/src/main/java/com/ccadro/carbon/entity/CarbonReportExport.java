package com.ccadro.carbon.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "carbon_report_export")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CarbonReportExport {
    @com.fasterxml.jackson.annotation.JsonIgnore
    @jakarta.persistence.Column(name = "search_document", insertable = false, updatable = false)
    private String searchDocument;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    UUID id;

    @Column(name = "report_name", nullable = false, length = 200)
    String reportName;

    @Column(name = "export_format", nullable = false, length = 20)
    String exportFormat = "CSV";

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "filter_params_json", columnDefinition = "json")
    String filterParamsJson;

    @Column(name = "total_shipments_count", nullable = false)
    Integer totalShipmentsCount = 0;

    @Column(name = "total_co2e_kg", nullable = true, precision = 14, scale = 4)
    BigDecimal totalCo2eKg = BigDecimal.ZERO;

    @Column(name = "file_hash", length = 128)
    String fileHash;

    @Column(name = "exported_by", nullable = false, length = 100)
    String exportedBy = "SYSTEM";

    @Column(name = "exported_at", nullable = false)
    Instant exportedAt = Instant.now();

    @Column(name = "total_co2_kg", precision = 14, scale = 4)
    BigDecimal totalCo2Kg;
}
