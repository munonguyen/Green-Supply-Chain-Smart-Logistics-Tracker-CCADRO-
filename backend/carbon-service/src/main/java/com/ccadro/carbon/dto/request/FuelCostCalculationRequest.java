package com.ccadro.carbon.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FuelCostCalculationRequest {

    /**
     * Loại nhiên liệu (vd: DIESEL_DO_005S, DIESEL_DO_0001S, BIO_GASOLINE_E5, GASOLINE_RON95,
     * BIODIESEL_B20, CNG_COMPRESSED, EV_GRID_VN)
     */
    @jakarta.validation.constraints.NotBlank
    String fuelType;

    /**
     * Hóa đơn tiền xăng/dầu thực tế (VNĐ). Chỉ cho biết lượng mua, không xác định lượng đã tiêu thụ.
     */
    @jakarta.validation.constraints.PositiveOrZero
    BigDecimal actualFuelCostVnd;

    /**
     * Đơn giá bán lẻ có thể ghi đè nếu tài xế đổ giá đặc thù (VNĐ/Lít). Nếu null, lấy từ
     * FuelPriceCatalog.
     */
    @jakarta.validation.constraints.Positive
    BigDecimal unitPriceVnd;

    /** Tải trọng hàng hóa thực chở trên chuyến (tấn). */
    @NotNull(message = "cargoWeightTons must not be null")
    @DecimalMin(value = "0.01", message = "cargoWeightTons must be > 0")
    BigDecimal cargoWeightTons;

    /** Quãng đường xe chạy thực tế theo GPS (km). */
    @NotNull(message = "distanceKm must not be null")
    @DecimalMin(value = "0.1", message = "distanceKm must be > 0")
    BigDecimal distanceKm;
}
