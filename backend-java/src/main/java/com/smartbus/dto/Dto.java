package com.smartbus.dto;

import java.util.List;

/** Request bodies. JSON uses snake_case (bus_id, event_id, ...). */
public final class Dto {
    private Dto() { }

    public record LoginRequest(String username, String password) { }

    /** One person crossing the line. eventId makes the request safe to repeat (same eventId = counted once). */
    public record PassengerEventIn(String eventId, String type, Integer trackId, Double confidence, String occurredAt) { }

    public record CountAdjustment(Integer passengers, Boolean resetTotals, String reason) { }

    /** A GPS fix. Send speedKmh or speedMps. simulated=true marks test coordinates. */
    public record GpsIn(Double lat, Double lon, Double accuracy, Double speedKmh, Double speedMps, String timestamp,
                        Boolean simulated) { }

    public record CameraStatusIn(String state, String detectionState, Double fps, Double avgConfidence,
                                 Integer peopleVisible, String error) { }

    public record ClientEventIn(String type, String message) { }

    public record BusCreate(String busId, String busNumber, String routeId, Integer capacity) { }

    public record StopDto(String name, Double lat, Double lon) { }

    public record RouteIn(String routeId, String name, List<StopDto> stops) { }

    public record RouteUpdate(String name, List<StopDto> stops) { }
}
