package com.ccadro.payment.configuration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@org.springframework.validation.annotation.Validated
@ConfigurationProperties(prefix = "ccadro.payment")
public class PaymentProperties {

    /**
     * Thuế giá trị gia tăng mặc định cho dịch vụ vận tải xanh (8%).
     */
    private boolean allowInstantConfirm = false;
    @jakarta.validation.constraints.DecimalMin("0.0")
    @jakarta.validation.constraints.DecimalMax("1.0")
    private double vatRate = 0.08;

    /**
     * Ưu đãi chiết khấu ESG cho xe đầu kéo điện (EV).
     */
    @jakarta.validation.constraints.DecimalMin("0.0")
    @jakarta.validation.constraints.DecimalMax(value="1.0",inclusive=false)
    private double evGreenDiscountRate = 0.05;

    /**
     * Ưu đãi chiết khấu ESG cho xe tải Hybrid LNG.
     */
    @jakarta.validation.constraints.DecimalMin("0.0")
    @jakarta.validation.constraints.DecimalMax(value="1.0",inclusive=false)
    private double lngGreenDiscountRate = 0.03;

    /**
     * Số ngày hạn mức công nợ Xanh Net-30.
     */
    private int net30Days = 30;

    /**
     * Hạn thanh toán mặc định cho hóa đơn trả ngay (ngày).
     */
    private int defaultDueDays = 3;

    /**
     * Thông tin tài khoản thụ hưởng VietQR / Napas.
     */
    private String merchantBankCode = "";
    private String merchantAccountNo = "";
    private String merchantAccountName = "";

    /**
     * Cấu hình cổng thanh toán bên thứ 3 (VNPay / PayOS) qua biến môi trường.
     */
    private String vnpayTmnCode = "";
    private String vnpayHashSecret = "";
    private String vnpayPayUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
    private String vnpayReturnUrl = "http://localhost:5173/customer?payment=vnpay-return";
    private String payosBaseUrl = "https://api-merchant.payos.vn";
    private String payosReturnUrl = "";
    private String payosCancelUrl = "";
    private String payosClientId = "";
    private String payosApiKey = "";
    private String payosChecksumKey = "";

    /**
     * Tham số mặc định Hợp đồng B2B & SLA.
     */
    private long defaultCreditLimitVnd = 500_000_000L;
    private double defaultSlaOnTimePct = 98.5;
    private double defaultMaxTempDeviationC = 2.0;
    private double defaultSlaPenaltyPct = 5.0;
}

