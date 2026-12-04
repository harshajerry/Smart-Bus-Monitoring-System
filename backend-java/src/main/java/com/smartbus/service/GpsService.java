package com.smartbus.service;

import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import com.smartbus.domain.GpsLocation;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.GpsPoint;
import com.smartbus.error.ApiException;
import com.smartbus.logic.GpsPolicy;
import com.smartbus.logic.TimeUtil;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.GpsLocationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Live location and route history. Simulated (test) coordinates are always flagged. */
@Service
public class GpsService {
    private final BusRepository buses;
    private final GpsLocationRepository locations;
    private final AlertService alerts;
    private final ActivityService activity;
    private final PresenceService presence;
    private final ViewFactory views;
    private final AppProps props;
    private final Clock clock;

    public GpsService(BusRepository buses, GpsLocationRepository locations, AlertService alerts, ActivityService activity,
                      PresenceService presence, ViewFactory views, AppProps props, Clock clock) {
        this.buses = buses;
        this.locations = locations;
        this.alerts = alerts;
        this.activity = activity;
        this.presence = presence;
        this.views = views;
        this.props = props;
        this.clock = clock;
    }

    /** source: BROWSER (phone / laptop GPS) or DEVICE (GPS module / tracker app). simulated=true overrides it with SIMULATED. */
    @Transactional
    public BusView record(String busId, Dto.GpsIn in, String source, String actor) {
        Validate.gps(in);
        Bus bus = buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus " + busId + " is not registered"));
        Instant now = clock.instant();
        Instant rec = TimeUtil.parse(in.timestamp());
        if (rec == null || rec.isAfter(now.plusSeconds(60))) rec = now;
        if (rec.isBefore(now.minus(24, ChronoUnit.HOURS))) throw ApiException.invalid("timestamp is more than 24 hours old");
        boolean simulated = Boolean.TRUE.equals(in.simulated());
        String src = simulated ? "SIMULATED" : source;
        Double kmh = GpsPolicy.toKmh(in.speedKmh(), in.speedMps());
        boolean newest = bus.lastGpsAt == null || !rec.isBefore(bus.lastGpsAt);

        if (newest) {
            bus.lastLat = in.lat();
            bus.lastLon = in.lon();
            bus.lastAccuracyM = in.accuracy();
            bus.lastSpeedKmh = kmh;
            bus.lastGpsAt = rec;
            bus.lastGpsSource = src;
            bus.lastGpsSimulated = simulated;
        }
        boolean store = !newest || bus.gpsStoredAt == null || Duration.between(bus.gpsStoredAt, rec).getSeconds() >= props.gpsStoreIntervalSeconds();
        if (store) {
            GpsLocation g = new GpsLocation();
            g.busId = busId;
            g.lat = in.lat();
            g.lon = in.lon();
            g.accuracyM = in.accuracy();
            g.speedKmh = kmh;
            g.source = src;
            g.simulated = simulated;
            g.recordedAt = rec;
            g.receivedAt = now;
            locations.save(g);
            if (newest) bus.gpsStoredAt = rec;
        }
        bus.updatedAt = now;
        presence.seen(bus, now);

        if (newest) {
            boolean weak = in.accuracy() != null && in.accuracy() > props.gpsWeakAccuracyM();
            if (weak) alerts.raise(busId, "gps_weak", "warning", "Weak GPS signal on bus " + bus.busNumber + ": accuracy about " + Math.round(in.accuracy()) + " m");
            else alerts.resolve(busId, "gps_weak", "GPS accuracy is good again on bus " + bus.busNumber);
            alerts.resolve(busId, "gps_lost", "GPS signal recovered on bus " + bus.busNumber);
            if (bus.gpsLoggedAt == null || Duration.between(bus.gpsLoggedAt, now).getSeconds() >= props.gpsLogIntervalSeconds()) {
                activity.log(busId, "GPS_UPDATE", String.format("Location %.5f, %.5f%s%s (%s)", in.lat(), in.lon(),
                        in.accuracy() != null ? ", accuracy " + Math.round(in.accuracy()) + " m" : "",
                        kmh != null ? ", " + Math.round(kmh) + " km/h" : "", simulated ? "SIMULATED test location" : src.toLowerCase()), null, actor);
                bus.gpsLoggedAt = now;
            }
        }
        buses.save(bus);
        BusView view = views.bus(bus);
        views.broadcast(bus);
        return view;
    }

    @Transactional(readOnly = true)
    public List<GpsPoint> history(String busId, Instant from, Instant to, int limit) {
        buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus not found"));
        Instant f = from != null ? from : clock.instant().minus(60, ChronoUnit.MINUTES);
        Instant t = to != null ? to : clock.instant().plusSeconds(120);
        List<GpsLocation> rows = new ArrayList<>(locations.findByBusIdAndRecordedAtBetweenOrderByRecordedAtDesc(busId, f, t,
                PageRequest.of(0, Math.max(1, Math.min(limit, 5000)))));
        Collections.reverse(rows);
        return rows.stream().map(g -> new GpsPoint(g.lat, g.lon, g.accuracyM, g.speedKmh, g.recordedAt, g.source, g.simulated)).toList();
    }

    /** Scheduled: a bus that is still sending other data but no location for a while has lost its GPS. */
    @Transactional
    public int checkLost() {
        Instant now = clock.instant();
        int n = 0;
        for (Bus b : buses.findAll()) {
            if (b.lastGpsAt == null || !views.isOnline(b, now)) continue;
            long age = Duration.between(b.lastGpsAt, now).getSeconds();
            if (age > props.gpsLostSeconds() && alerts.raise(b.busId, "gps_lost", "warning",
                    "GPS signal lost on bus " + b.busNumber + ": no location for " + age + " s")) {
                views.broadcast(b);
                n++;
            }
        }
        return n;
    }
}
