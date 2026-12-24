package com.smartcold.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The "smartcold.*" settings from application.properties. */
@ConfigurationProperties("smartcold")
public record SmartColdProperties(Jwt jwt, String demoPassword, String clientAddressHeader, Cors cors, Device device, Mqtt mqtt,
                                  Mail mail, Ml ml, Chat chat) {

    public record Jwt(String secret, long expiryMinutes) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Device(long offlineAfterSeconds, long checkIntervalMs) {
    }

    public record Mqtt(String url, String username, String password, String clientId) {
    }

    public record Ml(String url, String key, int timeoutSeconds, long firstCheckMs, long checkIntervalMs) {
    }

    public record Chat(String apiKey, String baseUrl, String model, String effort, int questionsPerHour) {
    }

    public record Mail(List<String> extraRecipients, long repeatAfterMinutes, long checkIntervalMs,
                       String websiteUrl) {
    }
}
