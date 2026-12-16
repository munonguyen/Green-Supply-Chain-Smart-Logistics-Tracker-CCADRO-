package com.ccadro.notification.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

@Data
@Component
@ConfigurationProperties(prefix = "notification.email")
public class EmailProperties {
    private String mode = "AUTO";
    private String brevoUrl = "https://api.brevo.com";
    private String brevoApikey = "";
    private String senderEmail = "";
    private String replyToEmail = "";
    private String senderName = "";
}
