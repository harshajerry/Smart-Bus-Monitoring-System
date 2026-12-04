package com.smartbus.dto;

import java.time.Instant;
import java.util.List;

/** Response bodies. */
public final class Views {
    private Views() { }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, String role) { }

    public record OccupancyView(int passengers, int capacity, int availableSeats, double percent, String status,
                                String statusLabel, int entered, int exited) { }

    /** state: none | live | weak | stale.  simulated=true means TEST coordinates, not a real bus position. */
    public record LocationView(double lat, double lon, Double accuracy, Double speedKmh, Instant recordedAt, String source,
                               boolean simulated, String state, Double ageSeconds) { }

    /** health: never | active | lost | stopped | error */
    public record CameraView(String state, String detectionState, Double fps, Double avgConfidence, Integer peopleVisible,
                             String error, Instant lastHeartbeat, Double ageSeconds, String health) { }

    public record JourneyView(Long id, String busId, String routeId, Instant startedAt, Instant endedAt, int startPassengers,
                              Integer endPassengers, int entries, int exits, int peakPassengers, boolean active) { }

    public record BusView(String busId, String busNumber, String routeId, String routeName, boolean online, Instant lastSeenAt,
                          Instant lastCountAt, Instant lastGpsAt, OccupancyView occupancy, LocationView location,
                          CameraView camera, JourneyView activeJourney, boolean hasDeviceKey) { }

    public record PublicLocation(double lat, double lon, Instant recordedAt, boolean simulated, String state) { }

    /** What a passenger may see. No device keys, no camera details, no admin data. */
    public record PublicBus(String busId, String busNumber, String routeId, String routeName, boolean online, int passengers,
                            int capacity, int availableSeats, double percent, String status, String statusLabel,
                            PublicLocation location, Instant lastCountAt, Instant lastGpsAt, Instant lastUpdated) { }

    public record PassengerEventView(Long id, String type, boolean applied, String rejectReason, Integer trackId,
                                     Double confidence, int countAfter, Instant occurredAt, String source) { }

    public record EventResult(boolean accepted, boolean duplicate, String reason, BusView bus) { }

    public record GpsPoint(double lat, double lon, Double accuracy, Double speedKmh, Instant recordedAt, String source,
                           boolean simulated) { }

    public record AlertView(Long id, String busId, String kind, String severity, String message, Instant createdAt,
                            Instant resolvedAt, boolean open) { }

    public record ActivityView(Long id, String busId, String kind, String message, Integer countAfter, String actor,
                               Instant createdAt) { }

    public record StopView(String name, double lat, double lon) { }

    public record RouteBus(String busId, String busNumber, int passengers, String status, boolean online) { }

    public record RouteView(String routeId, String name, List<StopView> stops, List<List<Double>> path, List<RouteBus> buses) { }

    public record HourPoint(String hour, int entries, int exits, int peak, double average) { }

    public record HourlyView(int hours, List<HourPoint> points, String peakHour) { }

    public record OccupancyConfig(int capacity, List<Category> categories) { }

    public record Category(String status, String label, int min, int max) { }
}
