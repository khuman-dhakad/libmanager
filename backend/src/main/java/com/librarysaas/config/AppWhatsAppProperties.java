package com.librarysaas.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.whatsapp")
public class AppWhatsAppProperties {

    private String apiBaseUrl = "https://graph.facebook.com/v21.0";
    private String phoneNumberId;
    private String accessToken;
    private String appSecret;
    private String webhookVerifyToken;
    private BigDecimal utilityBaseRateInr = new BigDecimal("0.1150");
    private BigDecimal utilityRateInclGstInr = new BigDecimal("0.1357");
    private BigDecimal gstRate = new BigDecimal("0.18");
    private int maxMessagesPerSecond = 50;
    private String utilityTemplateReceipt = "library_fee_receipt_pdf";
    private String utilityTemplateDue = "library_payment_due_notice";
    private String utilityTemplateExpiry = "library_seat_expiry_reminder";
}
