package com.librarysaas.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.security")
public class AppSecurityProperties {

    private Jwt jwt = new Jwt();
    private Pii pii = new Pii();
    private Otp otp = new Otp();
    private Storage storage = new Storage();
    private Cors cors = new Cors();
    private RateLimit rateLimit = new RateLimit();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private String issuer = "libmanager-saas";
        private long accessTokenTtlSeconds = 900;
        private long refreshTokenTtlSeconds = 2592000;
        private boolean cookieSecure = true;
        private String accessCookieName = "libmanager_access_token";
        private String refreshCookieName = "libmanager_refresh_token";
    }

    @Getter
    @Setter
    public static class Pii {
        private String aesKeyBase64;
    }

    @Getter
    @Setter
    public static class Otp {
        private String provider = "mock";
        private int length = 6;
        private long ttlSeconds = 300;
        private int maxRequestsPerWindow = 3;
        private long rateLimitWindowSeconds = 600;
        private int maxVerifyAttempts = 5;
        private String mockFixedCode = "";
        private String msg91BaseUrl = "https://control.msg91.com/api/v5";
        private String msg91AuthKey;
        private String msg91TemplateId;
        private String msg91SenderId = "LIBMGR";
    }

    @Getter
    @Setter
    public static class Storage {
        private String endpoint;
        private String bucket = "libmanager-assets";
        private String region = "auto";
        private String accessKeyId;
        private String secretAccessKey;
        private long presignExpiryMinutes = 5;
        private boolean pathStyleAccess = true;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:3000"));
    }

    @Getter
    @Setter
    public static class RateLimit {
        private boolean enabled = true;
        private int apiRequestsPerMinute = 120;
        private int authRequestsPerMinute = 30;
    }
}
