package com.smartbus;

import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import com.smartbus.dto.Views.ActivityView;
import com.smartbus.dto.Views.AlertView;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.PublicBus;
import com.smartbus.logic.OccupancyPolicy;
import com.smartbus.live.LiveBroadcaster;
import com.smartbus.repo.*;
import com.smartbus.service.*;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;

/** Test fixture: all services wired to in-memory fake repositories and a recording broadcaster (no Spring, no database). */
public class World {
    /** A clock the tests can move forward. */
    public static class MutableClock extends Clock {
        private Instant now;
        public MutableClock(Instant start) { this.now = start; }
        public void advance(long seconds) { now = now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    /** Remembers everything that would be pushed over WebSocket. */
    public static class RecordingBroadcaster implements LiveBroadcaster {
        public final List<BusView> busViews = new ArrayList<>();
        public final List<PublicBus> publicViews = new ArrayList<>();
        public final List<ActivityView> activities = new ArrayList<>();
        public final List<AlertView> alerts = new ArrayList<>();
        @Override public void bus(BusView full, PublicBus pub) { busViews.add(full); publicViews.add(pub); }
        @Override public void activity(ActivityView a) { activities.add(a); }
        @Override public void alert(AlertView a) { alerts.add(a); }
    }

    /** In-memory repository made with a dynamic proxy, so it works with the real Spring Data interfaces. */
    @SuppressWarnings("unchecked")
    static <R> R repo(Class<R> type, Map<String, Function<Object[], Object>> derived) {
        Map<Object, Object> store = new LinkedHashMap<>();
        long[] seq = {0};
        InvocationHandler h = (proxy, m, args) -> {
            String n = m.getName();
            Object[] a = args == null ? new Object[0] : args;
            switch (n) {
                case "save": {
                    Object e = a[0];
                    Field id = idField(e.getClass());
                    if (id.get(e) == null) id.set(e, ++seq[0]);
                    store.put(id.get(e), e);
                    return e;
                }
                case "findById": return Optional.ofNullable(store.get(a[0]));
                case "findAll": return new ArrayList<>(store.values());
                case "existsById": return store.containsKey(a[0]);
                case "deleteById": store.remove(a[0]); return null;
                case "count": return (long) store.size();
                case "toString": return type.getSimpleName() + store.values();
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == a[0];
                default:
                    Function<Object[], Object> f = derived.get(n);
                    if (f == null) throw new UnsupportedOperationException("fake repository has no " + n);
                    return f.apply(a);
            }
        };
        R r = (R) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, h);
        STORES.put(r, store);
        return r;
    }

    static final Map<Object, Map<Object, Object>> STORES = new IdentityHashMap<>();

    static Field idField(Class<?> c) throws Exception {
        for (Field f : c.getFields()) if (f.isAnnotationPresent(jakarta.persistence.Id.class)) return f;
        throw new IllegalStateException("no @Id on " + c);
    }

    @SuppressWarnings("unchecked")
    static <T> List<T> all(Object repo) { return new ArrayList<>((Collection<T>) STORES.get(repo).values()); }

    static <T> List<T> top(List<T> l, Object[] a, int pageIndex) {
        int n = ((org.springframework.data.domain.Pageable) a[pageIndex]).getPageSize();
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    // ---------------------------------------------------------------- the world
    public final MutableClock clock = new MutableClock(Instant.parse("2026-10-24T10:00:00Z"));
    public final AppProps props = new AppProps("x".repeat(40), 480, "admin", "admin123", "viewer", "viewer123", "http://x", 50,
            24, 50, 74, 30, 30, 60, 100, 15, 5, 60, 30, 5, 300, true);
    public final OccupancyPolicy policy = new OccupancyPolicy(24, 50, 74);
    public final RecordingBroadcaster live = new RecordingBroadcaster();

    public final BusRepository busRepo = repo(BusRepository.class, Map.of(
            "existsByRouteId", a -> World.<Bus>all(World.this.busRepo).stream().anyMatch(b -> a[0].equals(b.routeId)),
            "existsByBusNumber", a -> World.<Bus>all(World.this.busRepo).stream().anyMatch(b -> a[0].equals(b.busNumber)),
            "findByDeviceKeyHash", a -> World.<Bus>all(World.this.busRepo).stream().filter(b -> a[0].equals(b.deviceKeyHash)).findFirst(),
            "findByRouteId", a -> World.<Bus>all(World.this.busRepo).stream().filter(b -> a[0].equals(b.routeId)).toList()));
    public final RouteRepository routeRepo = repo(RouteRepository.class, Map.of());
    public final UserRepository userRepo = repo(UserRepository.class, Map.of(
            "findByUsername", a -> World.<com.smartbus.domain.AppUser>all(World.this.userRepo).stream().filter(u -> a[0].equals(u.username)).findFirst()));
    public final PassengerEventRepository eventRepo = repo(PassengerEventRepository.class, Map.of(
            "existsByBusIdAndEventUuid", a -> World.<com.smartbus.domain.PassengerEvent>all(World.this.eventRepo).stream().anyMatch(e -> a[0].equals(e.busId) && a[1].equals(e.eventUuid)),
            "findByBusIdAndOccurredAtBetweenOrderByOccurredAtDesc", a -> {
                List<com.smartbus.domain.PassengerEvent> l = new ArrayList<>(World.<com.smartbus.domain.PassengerEvent>all(World.this.eventRepo).stream()
                        .filter(e -> a[0].equals(e.busId) && !e.occurredAt.isBefore((Instant) a[1]) && !e.occurredAt.isAfter((Instant) a[2])).toList());
                l.sort((x, y) -> y.occurredAt.compareTo(x.occurredAt));
                return top(l, a, 3);
            },
            "deleteByBusId", a -> { STORES.get(World.this.eventRepo).values().removeIf(e -> a[0].equals(((com.smartbus.domain.PassengerEvent) e).busId)); return 0L; }));
    public final GpsLocationRepository gpsRepo = repo(GpsLocationRepository.class, Map.of(
            "findByBusIdAndRecordedAtBetweenOrderByRecordedAtDesc", a -> {
                List<com.smartbus.domain.GpsLocation> l = new ArrayList<>(World.<com.smartbus.domain.GpsLocation>all(World.this.gpsRepo).stream()
                        .filter(g -> a[0].equals(g.busId) && !g.recordedAt.isBefore((Instant) a[1]) && !g.recordedAt.isAfter((Instant) a[2])).toList());
                l.sort((x, y) -> y.recordedAt.compareTo(x.recordedAt));
                return top(l, a, 3);
            },
            "deleteByBusId", a -> { STORES.get(World.this.gpsRepo).values().removeIf(g -> a[0].equals(((com.smartbus.domain.GpsLocation) g).busId)); return 0L; }));
    public final CameraStatusRepository cameraRepo = repo(CameraStatusRepository.class, Map.of());
    public final ActivityRepository activityRepo = repo(ActivityRepository.class, Map.of(
            "findByCreatedAtBetweenOrderByCreatedAtDesc", a -> act(null, null, a),
            "findByBusIdAndCreatedAtBetweenOrderByCreatedAtDesc", a -> act(a[0], null, a),
            "findByKindAndCreatedAtBetweenOrderByCreatedAtDesc", a -> act(null, a[0], a),
            "findByBusIdAndKindAndCreatedAtBetweenOrderByCreatedAtDesc", a -> act(a[0], a[1], a)));
    public final AlertRepository alertRepo = repo(AlertRepository.class, Map.of(
            "findFirstByBusIdAndKindAndResolvedAtIsNull", a -> World.<com.smartbus.domain.Alert>all(World.this.alertRepo).stream()
                    .filter(x -> a[0].equals(x.busId) && a[1].equals(x.kind) && x.resolvedAt == null).findFirst(),
            "findAllByOrderByCreatedAtDesc", a -> top(sortedAlerts(null, false), a, 0),
            "findByBusIdOrderByCreatedAtDesc", a -> top(sortedAlerts((String) a[0], false), a, 1),
            "findByResolvedAtIsNullOrderByCreatedAtDesc", a -> top(sortedAlerts(null, true), a, 0)));
    public final JourneyRepository journeyRepo = repo(JourneyRepository.class, Map.of(
            "findFirstByBusIdAndEndedAtIsNull", a -> World.<com.smartbus.domain.Journey>all(World.this.journeyRepo).stream().filter(j -> a[0].equals(j.busId) && j.endedAt == null).findFirst(),
            "findByBusIdOrderByStartedAtDesc", a -> { List<com.smartbus.domain.Journey> l = new ArrayList<>(World.<com.smartbus.domain.Journey>all(World.this.journeyRepo).stream().filter(j -> a[0].equals(j.busId)).toList()); l.sort((x, y) -> y.startedAt.compareTo(x.startedAt)); return top(l, a, 1); },
            "findAllByOrderByStartedAtDesc", a -> { List<com.smartbus.domain.Journey> l = World.all(World.this.journeyRepo); l.sort((x, y) -> y.startedAt.compareTo(x.startedAt)); return top(l, a, 0); },
            "deleteByBusId", a -> { STORES.get(World.this.journeyRepo).values().removeIf(j -> a[0].equals(((com.smartbus.domain.Journey) j).busId)); return 0L; }));

    /** args are ([busId], [kind], from, to, page): the time range starts after the optional filters. */
    private Object act(Object bus, Object kind, Object[] a) {
        int f = (bus != null ? 1 : 0) + (kind != null ? 1 : 0);
        Instant from = (Instant) a[f], to = (Instant) a[f + 1];
        List<com.smartbus.domain.ActivityLog> l = new ArrayList<>(World.<com.smartbus.domain.ActivityLog>all(activityRepo).stream()
                .filter(x -> (bus == null || bus.equals(x.busId)) && (kind == null || kind.equals(x.kind))
                        && !x.createdAt.isBefore(from) && !x.createdAt.isAfter(to)).toList());
        l.sort((x, y) -> y.createdAt.compareTo(x.createdAt));
        return top(l, a, f + 2);
    }

    private List<com.smartbus.domain.Alert> sortedAlerts(String bus, boolean openOnly) {
        List<com.smartbus.domain.Alert> l = new ArrayList<>(World.<com.smartbus.domain.Alert>all(alertRepo).stream()
                .filter(x -> (bus == null || bus.equals(x.busId)) && (!openOnly || x.resolvedAt == null)).toList());
        l.sort((x, y) -> y.createdAt.compareTo(x.createdAt));
        return l;
    }

    public final ActivityService activity = new ActivityService(activityRepo, live, clock);
    public final AlertService alerts = new AlertService(alertRepo, activity, live, clock);
    public final PresenceService presence = new PresenceService(props, alerts, activity);
    public final ViewFactory views = new ViewFactory(routeRepo, cameraRepo, journeyRepo, props, policy, clock, live);
    public final PassengerService passengers = new PassengerService(busRepo, eventRepo, journeyRepo, alerts, activity, presence, views, policy, clock);
    public final GpsService gps = new GpsService(busRepo, gpsRepo, alerts, activity, presence, views, props, clock);
    public final CameraService camera = new CameraService(busRepo, cameraRepo, alerts, activity, presence, views, props, clock);
    public final BusService buses = new BusService(busRepo, routeRepo, eventRepo, gpsRepo, cameraRepo, journeyRepo, alerts, activity, views, policy, props, clock);
    public final RouteService routes = new RouteService(routeRepo, busRepo, activity, views, clock);
    public final JourneyService journeys = new JourneyService(journeyRepo, busRepo, activity, views, clock);
    public final ClientEventService clientEvents = new ClientEventService(busRepo, activity, alerts);

    /** Registers a bus the normal way (through the service). */
    public BusView addBus(String id, String number, String routeId, Integer capacity) {
        return buses.register(new com.smartbus.dto.Dto.BusCreate(id, number, routeId, capacity), "test");
    }

    public Bus bus(String id) { return busRepo.findById(id).orElseThrow(); }

    public List<ActivityView> activityOf(String busId, String kind) { return activity.search(busId, kind, null, null, 1000); }
}
