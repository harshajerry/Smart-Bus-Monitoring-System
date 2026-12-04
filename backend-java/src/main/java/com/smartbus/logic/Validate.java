package com.smartbus.logic;

import com.smartbus.dto.Dto;
import com.smartbus.error.ApiException;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Input checks. All failures become HTTP 422. */
public final class Validate {
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{1,40}$");
    public static final Set<String> CLIENT_EVENTS = Set.of("GPS_STARTED", "GPS_STOPPED", "GPS_ERROR", "GPS_RECOVERED", "NOTE");
    public static final Set<String> CAMERA_STATES = Set.of("STARTING", "RUNNING", "STOPPED", "ERROR", "DISCONNECTED");

    private Validate() { }

    public static String busId(String v) {
        if (v == null || !ID.matcher(v).matches()) throw ApiException.invalid("bus_id: 1-40 letters, digits, - or _");
        return v;
    }

    public static String optionalId(String field, String v) {
        if (v == null || v.isBlank()) return null;
        if (!ID.matcher(v).matches()) throw ApiException.invalid(field + ": only letters, digits, - and _ (max 40)");
        return v;
    }

    public static String text(String field, String v, int max, boolean required) {
        if (v == null || v.isBlank()) {
            if (required) throw ApiException.invalid(field + " must not be empty");
            return null;
        }
        if (v.trim().length() > max) throw ApiException.invalid(field + " is too long (max " + max + ")");
        return v.trim();
    }

    public static void range(String field, Double v, double lo, double hi) {
        if (v != null && (v.isNaN() || v < lo || v > hi)) throw ApiException.invalid(field + " must be between " + lo + " and " + hi);
    }

    public static void intRange(String field, Integer v, int lo, int hi) {
        if (v != null && (v < lo || v > hi)) throw ApiException.invalid(field + " must be between " + lo + " and " + hi);
    }

    public static int requireInt(String field, Integer v, int lo, int hi) {
        if (v == null) throw ApiException.invalid(field + " is required");
        intRange(field, v, lo, hi);
        return v;
    }

    public static void gps(Dto.GpsIn g) {
        if (g == null || g.lat() == null || g.lon() == null) throw ApiException.invalid("lat and lon are required");
        range("lat", g.lat(), -90, 90);
        range("lon", g.lon(), -180, 180);
        range("accuracy", g.accuracy(), 0, 100000);
        range("speed_kmh", g.speedKmh(), 0, 400);
        range("speed_mps", g.speedMps(), 0, 120);
    }

    public static void passengerEvent(Dto.PassengerEventIn e) {
        if (e == null) throw ApiException.invalid("Request body is missing");
        if (e.eventId() == null || e.eventId().isBlank() || e.eventId().length() > 64) throw ApiException.invalid("event_id is required (max 64 characters)");
        if (e.type() == null || !(e.type().equalsIgnoreCase("ENTRY") || e.type().equalsIgnoreCase("EXIT"))) throw ApiException.invalid("type must be ENTRY or EXIT");
        range("confidence", e.confidence(), 0, 1);
        intRange("track_id", e.trackId(), 0, Integer.MAX_VALUE);
    }

    public static void stops(List<Dto.StopDto> stops) {
        if (stops == null || stops.size() < 2) throw ApiException.invalid("A route needs at least 2 stops");
        if (stops.size() > 100) throw ApiException.invalid("A route can have at most 100 stops");
        for (Dto.StopDto s : stops) {
            if (s == null) throw ApiException.invalid("Invalid stop");
            text("stop name", s.name(), 80, true);
            if (s.lat() == null || s.lon() == null) throw ApiException.invalid("Every stop needs lat and lon");
            range("stop lat", s.lat(), -90, 90);
            range("stop lon", s.lon(), -180, 180);
        }
    }
}
