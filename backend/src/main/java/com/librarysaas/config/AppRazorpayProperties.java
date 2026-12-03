package com.librarysaas.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.razorpay")
public class AppRazorpayProperties {

    private String apiBaseUrl = "https://api.razorpay.com/v1";
    private String keyId;
    private String keySecret;
    private String webhookSecret;
    private BigDecimal gstRate = new BigDecimal("0.18");
}
