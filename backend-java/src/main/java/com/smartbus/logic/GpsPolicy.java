package com.smartbus.logic;

import java.time.Duration;
import java.time.Instant;

/** Decides how trustworthy a GPS fix is, and converts speeds. */
public final class GpsPolicy {
    private GpsPolicy() { }

    /** none = never had a fix, live = recent and accurate, weak = recent but inaccurate, stale = too old. */
    public static String state(Instant recordedAt, Double accuracyMetres, Instant now, int staleSeconds, int weakAccuracyMetres) {
        if (recordedAt == null) return "none";
        if (Duration.between(recordedAt, now).getSeconds() > staleSeconds) return "stale";
        if (accuracyMetres != null && accuracyMetres > weakAccuracyMetres) return "weak";
        return "live";
    }

    public static Double toKmh(Double kmh, Double metresPerSecond) {
        if (kmh != null) return kmh;
        return metresPerSecond == null ? null : Math.round(metresPerSecond * 3.6 * 10) / 10.0;
    }

    public static double haversineM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }
}
