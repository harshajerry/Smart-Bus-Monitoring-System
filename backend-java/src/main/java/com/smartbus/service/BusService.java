package com.smartbus.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.OccupancyConfig;
import com.smartbus.dto.Views.Category;
import com.smartbus.dto.Views.PublicBus;
import com.smartbus.error.ApiException;
import com.smartbus.logic.DeviceKeys;
import com.smartbus.logic.GpsPolicy;
import com.smartbus.logic.OccupancyPolicy;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.CameraStatusRepository;
import com.smartbus.repo.GpsLocationRepository;
import com.smartbus.repo.JourneyRepository;
import com.smartbus.repo.PassengerEventRepository;
import com.smartbus.repo.RouteRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fleet management: register / edit / delete buses, device keys, lookups for the dashboard and the passenger app. */
@Service
public class BusService {
    private final BusRepository buses;
    private final RouteRepository routes;
    private final PassengerEventRepository events;
    private final GpsLocationRepository locations;
    private final CameraStatusRepository cameras;
    private final JourneyRepository journeys;
    private final AlertService alerts;
    private final ActivityService activity;
    private final ViewFactory views;
    private final OccupancyPolicy policy;
    private final AppProps props;
    private final Clock clock;

    public BusService(BusRepository buses, RouteRepository routes, PassengerEventRepository events, GpsLocationRepository locations,
                      CameraStatusRepository cameras, JourneyRepository journeys, AlertService alerts, ActivityService activity,
                      ViewFactory views, OccupancyPolicy policy, AppProps props, Clock clock) {
        this.buses = buses;
        this.routes = routes;
        this.events = events;
        this.locations = locations;
        this.cameras = cameras;
        this.journeys = journeys;
        this.alerts = alerts;
        this.activity = activity;
        this.views = views;
        this.policy = policy;
        this.props = props;
        this.clock = clock;
    }

    private Bus load(String busId) {
        return buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus not found"));
    }

    private void checkRoute(String routeId) {
        if (routeId != null && !routes.existsById(routeId)) throw ApiException.badRequest("Route '" + routeId + "' does not exist. Create the route first.");
    }

    @Transactional
    public BusView register(Dto.BusCreate in, String actor) {
        if (in == null) throw ApiException.invalid("Request body is missing");
        String id = Validate.busId(in.busId());
        String number = Validate.text("bus_number", in.busNumber() == null || in.busNumber().isBlank() ? id : in.busNumber(), 60, true);
        String routeId = Validate.optionalId("route_id", in.routeId());
        Validate.intRange("capacity", in.capacity(), 1, 500);
        if (buses.existsById(id)) throw ApiException.conflict("A bus with this ID already exists");
        if (buses.existsByBusNumber(number)) throw ApiException.conflict("Bus number '" + number + "' is already used");
        checkRoute(routeId);
        Instant now = clock.instant();
        Bus b = new Bus();
        b.busId = id;
        b.busNumber = number;
        b.routeId = routeId;
        b.capacity = in.capacity() != null ? in.capacity() : props.defaultCapacity();
        b.createdAt = now;
        b.updatedAt = now;
        buses.save(b);
        activity.log(id, "BUS_REGISTERED", "Bus " + number + " registered (capacity " + b.capacity + (routeId != null ? ", route " + routeId : "") + ")", null, actor);
        views.broadcast(b);
        return views.bus(b);
    }

    /** Partial update: send only the fields to change. "route_id": null removes the bus from its route. */
    @Transactional
    public BusView update(String busId, JsonNode body, String actor) {
        Bus b = load(busId);
        List<String> changed = new ArrayList<>();
        if (body.hasNonNull("bus_number")) {
            String n = Validate.text("bus_number", body.get("bus_number").asText(), 60, true);
            if (!n.equals(b.busNumber) && buses.existsByBusNumber(n)) throw ApiException.conflict("Bus number '" + n + "' is already used");
            changed.add("number " + b.busNumber + " -> " + n);
            b.busNumber = n;
        }
        if (body.has("route_id")) {
            JsonNode r = body.get("route_id");
            String rid = r.isNull() ? null : Validate.optionalId("route_id", r.asText());
            checkRoute(rid);
            changed.add("route " + (b.routeId == null ? "none" : b.routeId) + " -> " + (rid == null ? "none" : rid));
            b.routeId = rid;
        }
        if (body.hasNonNull("capacity")) {
            int c = body.get("capacity").asInt();
            Validate.intRange("capacity", c, 1, 500);
            changed.add("capacity " + b.capacity + " -> " + c);
            b.capacity = c;
            if (b.passengers > c) {
                activity.log(busId, "COUNT_ADJUSTED", "Passenger count reduced from " + b.passengers + " to " + c + " because the capacity was lowered", c, actor);
                b.passengers = c;
            }
        }
        b.updatedAt = clock.instant();
        buses.save(b);
        activity.log(busId, "BUS_UPDATED", "Bus details changed: " + (changed.isEmpty() ? "nothing" : String.join("; ", changed)), null, actor);
        views.broadcast(b);
        return views.bus(b);
    }

    @Transactional
    public void delete(String busId, String actor) {
        Bus b = load(busId);
        events.deleteByBusId(busId);
        locations.deleteByBusId(busId);
        journeys.deleteByBusId(busId);
        cameras.deleteById(busId);
        buses.deleteById(busId);
        activity.log(busId, "BUS_DELETED", "Bus " + b.busNumber + " deleted with its history", null, actor);
    }

    /** Creates a new device key for the bus. The plain key is returned ONCE; only its hash is stored. */
    @Transactional
    public Map<String, Object> createDeviceKey(String busId, String actor) {
        Bus b = load(busId);
        String key = DeviceKeys.generate();
        b.deviceKeyHash = DeviceKeys.hash(key);
        b.updatedAt = clock.instant();
        buses.save(b);
        activity.log(busId, "DEVICE_KEY_CREATED", "A new GPS device key was created for bus " + b.busNumber + " (old key no longer works)", null, actor);
        return Map.of("bus_id", busId, "device_key", key, "note", "Copy this key now. It cannot be shown again.");
    }

    @Transactional(readOnly = true)
    public Optional<Bus> findByDeviceKey(String key) {
        if (key == null || key.isBlank()) return Optional.empty();
        return buses.findByDeviceKeyHash(DeviceKeys.hash(key));
    }

    @Transactional(readOnly = true)
    public BusView get(String busId) {
        return views.bus(load(busId));
    }

    @Transactional(readOnly = true)
    public List<BusView> list(String routeId) {
        return buses.findAll().stream()
                .filter(b -> routeId == null || routeId.isBlank() || routeId.equals(b.routeId))
                .sorted(Comparator.comparing((Bus b) -> b.busNumber))
                .map(views::bus).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> nearby(double lat, double lon, double radiusM) {
        Validate.range("lat", lat, -90, 90);
        Validate.range("lon", lon, -180, 180);
        List<Map<String, Object>> out = new ArrayList<>();
        Instant now = clock.instant();
        for (Bus b : buses.findAll()) {
            if (b.lastLat == null || !views.isOnline(b, now)) continue;
            double d = GpsPolicy.haversineM(lat, lon, b.lastLat, b.lastLon);
            if (d <= radiusM) out.add(Map.of("bus_id", b.busId, "bus_number", b.busNumber, "distance_m", Math.round(d * 10) / 10.0));
        }
        out.sort(Comparator.comparingDouble(m -> (Double) m.get("distance_m")));
        return out;
    }

    // ---------------------------------------------------------------- passenger app (no login)
    @Transactional(readOnly = true)
    public List<PublicBus> publicList(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        return buses.findAll().stream()
                .filter(b -> q.isEmpty() || b.busNumber.toLowerCase().contains(q) || b.busId.toLowerCase().contains(q))
                .sorted(Comparator.comparing((Bus b) -> b.busNumber))
                .map(views::publicBus).toList();
    }

    @Transactional(readOnly = true)
    public PublicBus publicOne(String busIdOrNumber) {
        Bus b = buses.findById(busIdOrNumber).orElse(null);
        if (b == null) b = buses.findAll().stream().filter(x -> x.busNumber.equalsIgnoreCase(busIdOrNumber)).findFirst().orElse(null);
        if (b == null) throw ApiException.notFound("Bus not found");
        return views.publicBus(b);
    }

    public OccupancyConfig occupancyConfig(int capacity) {
        int cap = capacity > 0 ? capacity : props.defaultCapacity();
        int[] ub = policy.upperBounds(cap);
        List<Category> cats = List.of(
                new Category("free", "Free", 0, ub[0]),
                new Category("less", "Less Crowded", ub[0] + 1, ub[1]),
                new Category("medium", "Medium", ub[1] + 1, ub[2]),
                new Category("full", "Full", ub[2] + 1, cap));
        return new OccupancyConfig(cap, cats);
    }

    // ---------------------------------------------------------------- scheduled work
    @Transactional
    public int checkOffline() {
        Instant now = clock.instant();
        int n = 0;
        for (Bus b : buses.findAll()) {
            if (b.lastSeenAt == null || views.isOnline(b, now)) continue;
            long secs = java.time.Duration.between(b.lastSeenAt, now).getSeconds();
            if (alerts.raise(b.busId, "bus_offline", "warning", "Bus " + b.busNumber + " stopped sending data (last seen " + secs + " s ago)")) {
                views.broadcast(b);
                n++;
            }
        }
        return n;
    }

    /** Removes history older than the retention period. */
    @Transactional
    public void purgeOld() {
        Instant cutoff = clock.instant().minus(props.retentionDays(), ChronoUnit.DAYS);
        events.deleteByOccurredAtBefore(cutoff);
        locations.deleteByRecordedAtBefore(cutoff);
    }
}
