package com.ccadro.asset.warehouse;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class WarehouseDtos {
    private WarehouseDtos() {}

    public record Register(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,40}") String code,
            @NotBlank @Size(max = 100) String ownerCustomerId,
            @NotBlank @Pattern(regexp = "INTERNAL|EXTERNAL") String authority,
            @Size(max = 80) String externalKeyAlias) {}

    public record StockReceipt(
            @NotBlank @Size(max = 120) String reference,
            @NotBlank @Size(max = 100) String skuCode,
            @Size(max = 100) String lotCode,
            @NotBlank @Size(max = 30) String unitCode,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6)
                    BigDecimal quantity,
            LocalDate expiresOn) {}

    public record Line(
            @NotBlank String manifestItemCode,
            @NotBlank @Size(max = 100) String skuCode,
            @Size(max = 100) String lotCode,
            @NotBlank @Size(max = 30) String unitCode,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6)
                    BigDecimal quantity) {}

    public record Release(
            @NotBlank @Size(max = 120) String reference,
            @NotNull UUID shipmentId,
            @NotBlank String containerCode,
            Instant expiresAt,
            @NotEmpty @Size(max = 500) List<@Valid Line> lines) {}

    /**
     * The external authority attests an already-posted goods issue; Verdant never decrements that
     * stock again.
     */
    public record ExternalRelease(
            @NotBlank String warehouseCode,
            @NotBlank @Size(max = 80) String sourceRevision,
            @NotNull Instant goodsIssuedAt,
            @NotNull @Valid Release release) {}

    public record LoadedLine(
            @NotNull UUID lineId,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6)
                    BigDecimal quantity) {}

    public record ItemCount(
            @NotBlank String manifestItemCode,
            @Min(1) int parcelCount,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 6)
                    BigDecimal weightKg) {}

    public record Load(
            @NotBlank @Size(max = 120) String reference,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference,
            @NotEmpty @Size(max = 500) List<@Valid LoadedLine> lines,
            @NotEmpty @Size(max = 500) List<@Valid ItemCount> items) {}

    public record Cancel(
            @NotBlank @Size(max = 120) String reference,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}

    public record ReturnLine(
            @NotNull UUID lineId,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6)
                    BigDecimal quantity) {}

    public record StockReturn(
            @NotBlank @Size(max = 120) String reference,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference,
            @NotEmpty @Size(max = 500) List<@Valid ReturnLine> lines) {}

    public record Receipt(
            @NotBlank String shipmentCode,
            @NotBlank String hubCode,
            @NotBlank String sealNumber,
            @Min(1) int parcelCount,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 6)
                    BigDecimal weightKg,
            @NotBlank @Size(min = 10, max = 2000) String evidenceReference) {}
}
