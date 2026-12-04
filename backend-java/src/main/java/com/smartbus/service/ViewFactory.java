package com.smartbus.service;

import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import com.smartbus.domain.CameraStatus;
import com.smartbus.domain.Journey;
import com.smartbus.domain.RouteEntity;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.CameraView;
import com.smartbus.dto.Views.JourneyView;
import com.smartbus.dto.Views.LocationView;
import com.smartbus.dto.Views.OccupancyView;
import com.smartbus.dto.Views.PublicBus;
import com.smartbus.dto.Views.PublicLocation;
import com.smartbus.live.LiveBroadcaster;
import com.smartbus.logic.GpsPolicy;
import com.smartbus.logic.OccupancyPolicy;
import com.smartbus.repo.CameraStatusRepository;
import com.smartbus.repo.JourneyRepository;
import com.smartbus.repo.RouteRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

/** Builds the JSON views (admin and passenger) from the stored records. One place, so every screen shows the same numbers. */
@Component
public class ViewFactory {
    private final RouteRepository routes;
    private final CameraStatusRepository cameras;
    private final JourneyRepository journeys;
    private final AppProps props;
    private final OccupancyPolicy policy;
    private final Clock clock;
    private final LiveBroadcaster live;

    public ViewFactory(RouteRepository routes, CameraStatusRepository cameras, JourneyRepository journeys, AppProps props,
                       OccupancyPolicy policy, Clock clock, LiveBroadcaster live) {
        this.routes = routes;
        this.cameras = cameras;
        this.journeys = journeys;
        this.props = props;
        this.policy = policy;
        this.clock = clock;
        this.live = live;
    }

    /** Pushes the bus (admin view + passenger view) to every connected screen. */
    public void broadcast(Bus b) {
        live.bus(bus(b), publicBus(b));
    }

    private static Double age(Instant t, Instant now) {
        return t == null ? null : Math.round(Duration.between(t, now).toMillis() / 100.0) / 10.0;
    }

    public boolean isOnline(Bus b, Instant now) {
        return b.lastSeenAt != null && Duration.between(b.lastSeenAt, now).getSeconds() <= props.offlineAfterSeconds();
    }

    public OccupancyView occupancy(Bus b) {
        String status = policy.status(b.passengers, b.capacity);
        return new OccupancyView(b.passengers, b.capacity, Math.max(0, b.capacity - b.passengers),
                OccupancyPolicy.percent(b.passengers, b.capacity), status, OccupancyPolicy.label(status), b.entered, b.exited);
    }

    public LocationView location(Bus b, Instant now) {
        if (b.lastLat == null || b.lastLon == null) return null;
        String state = GpsPolicy.state(b.lastGpsAt, b.lastAccuracyM, now, props.gpsStaleSeconds(), props.gpsWeakAccuracyM());
        return new LocationView(b.lastLat, b.lastLon, b.lastAccuracyM, b.lastSpeedKmh, b.lastGpsAt, b.lastGpsSource,
                b.lastGpsSimulated, state, age(b.lastGpsAt, now));
    }

    public CameraView camera(String busId, Instant now) {
        CameraStatus c = cameras.findById(busId).orElse(null);
        if (c == null) return new CameraView("NONE", null, null, null, null, null, null, null, "never");
        Double ageS = age(c.lastHeartbeat, now);
        String health;
        switch (c.state) {
            case "RUNNING": health = (ageS != null && ageS <= props.cameraLostSeconds()) ? "active" : "lost"; break;
            case "STARTING": health = "active"; break;
            case "LOST": health = "lost"; break;
            case "STOPPED": health = "stopped"; break;
            default: health = "error";
        }
        return new CameraView(c.state, c.detectionState, c.fps, c.avgConfidence, c.peopleVisible, c.errorMessage, c.lastHeartbeat, ageS, health);
    }

    public static JourneyView journey(Journey j) {
        if (j == null) return null;
        return new JourneyView(j.id, j.busId, j.routeId, j.startedAt, j.endedAt, j.startPassengers, j.endPassengers, j.entries,
                j.exits, j.peakPassengers, j.endedAt == null);
    }

    public BusView bus(Bus b) {
        Instant now = clock.instant();
        RouteEntity r = b.routeId == null ? null : routes.findById(b.routeId).orElse(null);
        Journey j = journeys.findFirstByBusIdAndEndedAtIsNull(b.busId).orElse(null);
        return new BusView(b.busId, b.busNumber, b.routeId, r == null ? null : r.name, isOnline(b, now), b.lastSeenAt,
                b.lastCountAt, b.lastGpsAt, occupancy(b), location(b, now), camera(b.busId, now), journey(j), b.deviceKeyHash != null);
    }

    public PublicBus publicBus(Bus b) {
        Instant now = clock.instant();
        RouteEntity r = b.routeId == null ? null : routes.findById(b.routeId).orElse(null);
        OccupancyView o = occupancy(b);
        LocationView l = location(b, now);
        PublicLocation pl = l == null ? null : new PublicLocation(l.lat(), l.lon(), l.recordedAt(), l.simulated(), l.state());
        Instant updated = b.lastCountAt == null ? b.lastGpsAt : (b.lastGpsAt == null || b.lastCountAt.isAfter(b.lastGpsAt) ? b.lastCountAt : b.lastGpsAt);
        return new PublicBus(b.busId, b.busNumber, b.routeId, r == null ? null : r.name, isOnline(b, now), b.passengers, b.capacity,
                o.availableSeats(), o.percent(), o.status(), o.statusLabel(), pl, b.lastCountAt, b.lastGpsAt, updated);
    }
}
