package com.jobolio.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    String frontendUrl,
    String storageDir,
    Jwt jwt,
    Security security,
    Gemini gemini,
    Gmail gmail,
    Calendar calendar
) {
    public record Jwt(String secret, long expirationMs, long refreshExpirationMs) {}
    public record Security(String tokenEncryptionKey) {}
    public record Gemini(String apiKey, String model, String baseUrl) {}
    public record Gmail(String clientId, String clientSecret, String redirectUri, String scopes) {}
    public record Calendar(boolean googleEnabled) {}
}
