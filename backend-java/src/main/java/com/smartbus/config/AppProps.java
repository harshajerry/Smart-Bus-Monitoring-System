package com.smartbus.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings from application.properties (prefix "app"). Secrets come from environment variables. */
@ConfigurationProperties(prefix = "app")
public record AppProps(
        String jwtSecret, int jwtExpireMinutes,
        String adminUsername, String adminPassword, String viewerUsername, String viewerPassword,
        String corsOrigins, int defaultCapacity,
        int freeMaxPercent, int lessMaxPercent, int mediumMaxPercent,
        int offlineAfterSeconds, int gpsStaleSeconds, int gpsLostSeconds, int gpsWeakAccuracyM, int cameraLostSeconds,
        int gpsStoreIntervalSeconds, int gpsLogIntervalSeconds, int retentionDays,
        int loginMaxFailures, int loginLockSeconds, boolean seedOnStart) {

    public List<String> corsList() {
        return Arrays.stream(corsOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public boolean usesDefaultSecrets() {
        return jwtSecret.startsWith("dev-only") || "admin123".equals(adminPassword) || "viewer123".equals(viewerPassword);
    }
}
