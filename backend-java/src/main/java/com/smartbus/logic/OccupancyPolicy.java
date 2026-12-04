package com.smartbus.logic;

/**
 * Occupancy categories. Limits are percentages of the bus capacity (configurable in application.properties).
 * With the defaults 24 / 50 / 74 and capacity 50 this gives exactly:
 *   Free 0-12, Less Crowded 13-25, Medium 26-37, Full 38-50.
 * Integer arithmetic is used so there are no rounding surprises.
 */
public final class OccupancyPolicy {
    private final int freeMaxPercent;
    private final int lessMaxPercent;
    private final int mediumMaxPercent;

    public OccupancyPolicy(int freeMaxPercent, int lessMaxPercent, int mediumMaxPercent) {
        if (freeMaxPercent < 0 || freeMaxPercent >= lessMaxPercent || lessMaxPercent >= mediumMaxPercent || mediumMaxPercent >= 100) {
            throw new IllegalArgumentException("occupancy percentages must satisfy 0 <= free < less < medium < 100");
        }
        this.freeMaxPercent = freeMaxPercent;
        this.lessMaxPercent = lessMaxPercent;
        this.mediumMaxPercent = mediumMaxPercent;
    }

    /** free | less | medium | full | unknown */
    public String status(int passengers, int capacity) {
        if (capacity <= 0) return "unknown";
        long scaled = passengers * 100L;
        if (scaled <= (long) freeMaxPercent * capacity) return "free";
        if (scaled <= (long) lessMaxPercent * capacity) return "less";
        if (scaled <= (long) mediumMaxPercent * capacity) return "medium";
        return "full";
    }

    /** Highest passenger number of each category for a capacity: {free, less, medium}. Full is the rest up to capacity. */
    public int[] upperBounds(int capacity) {
        return new int[]{freeMaxPercent * capacity / 100, lessMaxPercent * capacity / 100, mediumMaxPercent * capacity / 100};
    }

    public static String label(String status) {
        switch (status) {
            case "free": return "Free";
            case "less": return "Less Crowded";
            case "medium": return "Medium";
            case "full": return "Full";
            default: return "Unknown";
        }
    }

    public static double percent(int passengers, int capacity) {
        return capacity <= 0 ? 0.0 : Math.round(passengers * 1000.0 / capacity) / 10.0;
    }
}
