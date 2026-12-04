package com.smartbus.logic;

import com.smartbus.error.ApiException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

public final class TimeUtil {
    private TimeUtil() { }

    /** ISO-8601 (with Z, with +00:00, or without zone = UTC) or a Unix time in seconds / milliseconds. Blank gives null. */
    public static Instant parse(String s) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        if (t.matches("^\\d{9,13}(\\.\\d+)?$")) {
            double v = Double.parseDouble(t);
            return v > 1e11 ? Instant.ofEpochMilli((long) v) : Instant.ofEpochMilli((long) (v * 1000));
        }
        try { return Instant.parse(t); } catch (DateTimeParseException ignored) { /* try next */ }
        try { return OffsetDateTime.parse(t).toInstant(); } catch (DateTimeParseException ignored) { /* try next */ }
        try { return LocalDateTime.parse(t).toInstant(ZoneOffset.UTC); }
        catch (DateTimeParseException e) { throw ApiException.invalid("time must be ISO-8601 (2026-10-22T10:15:30Z) or Unix seconds"); }
    }
}
