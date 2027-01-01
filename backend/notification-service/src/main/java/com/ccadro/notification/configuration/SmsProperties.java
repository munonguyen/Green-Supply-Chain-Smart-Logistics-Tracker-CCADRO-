package com.ccadro.notification.configuration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "notification.sms")
public class SmsProperties {
    /** AUTO (use live provider when configured, otherwise SANDBOX), LIVE, or SANDBOX. */
    private String mode = "AUTO";
    /** Supported Vietnamese SMS providers: EOTP, ESMS or SPEEDSMS. */
    private String provider = "ESMS";

    // ViHAT eOTP (eotp.com.vn) configuration
    private String eotpBaseUrl = "https://eotp.com.vn/api/v1";
    private String eotpApiKey = "";
    private String eotpApiSecret = "";
    private String eotpChannel = "sms";
    private boolean eotpSandbox = false;
    private boolean eotpPopupEnabled = true;

    // eSMS.vn configuration
    private String esmsUrl = "https://rest.esms.vn/MainService.svc/json/SendMultipleMessage_V4_post_json/";
    private String esmsApiKey = "";
    private String esmsSecretKey = "";
    private String esmsBrandname = "";
    private String esmsSmsType = "2";

    // SpeedSMS.vn configuration
    private String speedsmsUrl = "https://api.speedsms.vn/index.php/sms/send";
    private String speedsmsAccessToken = "";
    private String speedsmsSender = "";
    private int speedsmsType = 2;
}
