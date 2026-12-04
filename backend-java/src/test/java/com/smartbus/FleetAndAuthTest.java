package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbus.domain.AppUser;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.PublicBus;
import com.smartbus.service.AuthService;
import com.smartbus.service.TokenIssuer;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class FleetAndAuthTest {
    private World w;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        w = new World();
        w.routes.create(new Dto.RouteIn("R1", "AMC - City", List.of(new Dto.StopDto("A", 12.86, 77.59), new Dto.StopDto("B", 12.96, 77.60))), "admin");
    }

    private Dto.PassengerEventIn ev(String id, String type) { return new Dto.PassengerEventIn(id, type, 1, 0.9, null); }

    private BusView patch(String id, String body) throws Exception { return w.buses.update(id, json.readTree(body), "admin"); }

    // ------------------------------------------------------------------ fleet
    @Test
    void busRegistrationUsesCapacity50ByDefaultAndChecksTheInput() {
        BusView v = w.addBus("BUS010", "KA-01-AB-1234", "R1", null);
        assertEquals(50, v.occupancy().capacity());
        assertEquals("R1", v.routeId());
        assertEquals("AMC - City", v.routeName());
        assertEquals("KA-01-AB-1234", v.busNumber());
        assertEquals(1, w.activityOf("BUS010", "BUS_REGISTERED").size());
        Check.status(409, () -> w.addBus("BUS010", "OTHER", null, null));
        Check.status(409, () -> w.addBus("BUS011", "KA-01-AB-1234", null, null));
        Check.status(400, () -> w.addBus("BUS012", "KA-9", "NOPE", null));
        Check.status(422, () -> w.addBus("bad id", "KA-9", null, null));
        Check.status(422, () -> w.addBus("BUS013", "KA-9", null, 0));
        Check.status(422, () -> w.addBus("BUS013", "KA-9", null, 501));
    }

    @Test
    void busNumberRouteAndCapacityCanBeEdited() throws Exception {
        w.addBus("BUS010", "KA-01", null, 50);
        w.routes.create(new Dto.RouteIn("R2", "Second", List.of(new Dto.StopDto("A", 12.9, 77.5), new Dto.StopDto("B", 13.0, 77.6))), "admin");
        BusView v = patch("BUS010", "{\"bus_number\":\"KA-02-NEW\",\"route_id\":\"R2\",\"capacity\":40}");
        assertEquals("KA-02-NEW", v.busNumber());
        assertEquals("R2", v.routeId());
        assertEquals(40, v.occupancy().capacity());
        assertNull(patch("BUS010", "{\"route_id\":null}").routeId());
        Check.status(400, () -> patch("BUS010", "{\"route_id\":\"NOPE\"}"));
        Check.status(422, () -> patch("BUS010", "{\"capacity\":0}"));
        w.addBus("BUS011", "KA-03", null, 50);
        Check.status(409, () -> patch("BUS011", "{\"bus_number\":\"KA-02-NEW\"}"));
        Check.status(404, () -> patch("NOPE", "{\"bus_number\":\"X\"}"));
        assertTrue(w.activityOf("BUS010", "BUS_UPDATED").get(0).actor().equals("admin"));
    }

    @Test
    void loweringTheCapacityNeverLeavesMorePassengersThanSeats() throws Exception {
        w.addBus("BUS010", "KA-01", null, 50);
        for (int i = 0; i < 30; i++) w.passengers.record("BUS010", ev("e" + i, "ENTRY"), "BROWSER", "admin");
        BusView v = patch("BUS010", "{\"capacity\":20}");
        assertEquals(20, v.occupancy().passengers());
        assertEquals("full", v.occupancy().status());
    }

    @Test
    void deletingABusRemovesItsRecords() {
        w.addBus("BUS010", "KA-01", null, 50);
        w.passengers.record("BUS010", ev("e1", "ENTRY"), "BROWSER", "admin");
        w.gps.record("BUS010", new Dto.GpsIn(12.9, 77.6, 5.0, null, null, null, false), "BROWSER", "admin");
        w.buses.delete("BUS010", "admin");
        Check.status(404, () -> w.buses.get("BUS010"));
        assertEquals(0, World.all(w.eventRepo).size());
        assertEquals(0, World.all(w.gpsRepo).size());
        assertEquals(1, w.activityOf("BUS010", "BUS_DELETED").size());
    }

    @Test
    void routesCanBeCreatedChangedAndOnlyDeletedWhenUnused() {
        Check.status(409, () -> w.routes.create(new Dto.RouteIn("R1", "x", List.of(new Dto.StopDto("A", 1.0, 1.0), new Dto.StopDto("B", 2.0, 2.0))), "admin"));
        Check.status(422, () -> w.routes.create(new Dto.RouteIn("R9", "x", List.of(new Dto.StopDto("A", 1.0, 1.0))), "admin"));
        Check.status(422, () -> w.routes.create(new Dto.RouteIn("R9", "x", List.of(new Dto.StopDto("A", 91.0, 1.0), new Dto.StopDto("B", 2.0, 2.0))), "admin"));
        var r = w.routes.update("R1", new Dto.RouteUpdate("Renamed", List.of(new Dto.StopDto("A", 12.9, 77.6), new Dto.StopDto("B", 12.95, 77.65), new Dto.StopDto("C", 13.0, 77.7))), "admin");
        assertEquals("Renamed", r.name());
        assertEquals(3, r.path().size());
        w.addBus("BUS010", "KA-01", "R1", null);
        Check.status(409, () -> w.routes.delete("R1", "admin"));
        w.buses.delete("BUS010", "admin");
        w.routes.delete("R1", "admin");
        Check.status(404, () -> w.routes.get("R1"));
    }

    @Test
    void journeysCannotOverlapOnTheSameBus() {
        w.addBus("BUS010", "KA-01", "R1", null);
        var j = w.journeys.start("BUS010", "admin");
        assertTrue(j.active());
        Check.status(409, () -> w.journeys.start("BUS010", "admin"));
        w.journeys.end(j.id(), "admin");
        assertNotNull(w.journeys.start("BUS010", "admin"));
        assertEquals(2, w.journeys.list("BUS010", 10).size());
        Check.status(404, () -> w.journeys.end(9999L, "admin"));
    }

    // ------------------------------------------------------------------ device keys
    @Test
    void deviceKeyIsShownOnceAndOnlyItsHashIsStored() {
        w.addBus("BUS010", "KA-01", null, 50);
        assertFalse(w.buses.get("BUS010").hasDeviceKey());
        String key = (String) w.buses.createDeviceKey("BUS010", "admin").get("device_key");
        assertTrue(w.buses.get("BUS010").hasDeviceKey());
        assertNotEquals(key, w.bus("BUS010").deviceKeyHash);
        assertEquals("BUS010", w.buses.findByDeviceKey(key).orElseThrow().busId);
        assertTrue(w.buses.findByDeviceKey("wrong").isEmpty());
        assertTrue(w.buses.findByDeviceKey(null).isEmpty());
        String newKey = (String) w.buses.createDeviceKey("BUS010", "admin").get("device_key");
        assertNotEquals(key, newKey);
        assertTrue(w.buses.findByDeviceKey(key).isEmpty());
        assertFalse(w.activityOf("BUS010", "DEVICE_KEY_CREATED").get(0).message().contains(newKey));
    }

    // ------------------------------------------------------------------ passenger app
    @Test
    void passengerViewShowsOnlyWhatPassengersMayKnow() {
        List<String> fields = Arrays.stream(PublicBus.class.getRecordComponents()).map(RecordComponent::getName).toList();
        assertFalse(fields.contains("camera"));
        assertFalse(fields.contains("deviceKey"));
        assertFalse(fields.contains("hasDeviceKey"));
        assertFalse(fields.contains("activeJourney"));
        assertFalse(fields.contains("entered"));
        assertTrue(fields.containsAll(List.of("busNumber", "routeName", "passengers", "capacity", "availableSeats", "status", "statusLabel", "location", "lastUpdated")));
    }

    @Test
    void passengerSearchFindsBusesByNumberAndMatchesTheAdminNumbers() {
        w.addBus("BUS010", "KA-01-F-1001", "R1", null);
        w.addBus("BUS011", "KA-05-X-9999", "R1", null);
        for (int i = 0; i < 32; i++) w.passengers.record("BUS010", ev("e" + i, "ENTRY"), "BROWSER", "admin");
        assertEquals(1, w.buses.publicList("9999").size());
        assertEquals(2, w.buses.publicList("").size());
        assertEquals(1, w.buses.publicList("ka-01").size());
        PublicBus pub = w.buses.publicOne("KA-01-F-1001");
        BusView admin = w.buses.get("BUS010");
        assertEquals(32, pub.passengers());
        assertEquals(50, pub.capacity());
        assertEquals(18, pub.availableSeats());
        assertEquals("medium", pub.status());
        assertEquals("Medium", pub.statusLabel());
        assertEquals(admin.occupancy().passengers(), pub.passengers());
        assertEquals(admin.occupancy().percent(), pub.percent(), 0.0001);
        assertEquals(admin.occupancy().status(), pub.status());
        Check.status(404, () -> w.buses.publicOne("NOPE"));
    }

    @Test
    void theCategoryRangesShownOnScreenAreTheConfiguredOnes() {
        var cfg = w.buses.occupancyConfig(50);
        assertEquals(50, cfg.capacity());
        assertEquals(List.of("free", "less", "medium", "full"), cfg.categories().stream().map(c -> c.status()).toList());
        assertEquals(List.of(0, 13, 26, 38), cfg.categories().stream().map(c -> c.min()).toList());
        assertEquals(List.of(12, 25, 37, 50), cfg.categories().stream().map(c -> c.max()).toList());
        assertEquals(50, w.buses.occupancyConfig(0).capacity());
    }

    // ------------------------------------------------------------------ activity log
    @Test
    void activityCanBeFilteredByBusTypeAndDate() {
        w.addBus("BUS010", "KA-01", null, 50);
        w.addBus("BUS011", "KA-02", null, 50);
        Instant t0 = w.clock.instant();
        w.passengers.record("BUS010", ev("a", "ENTRY"), "BROWSER", "admin");
        w.clock.advance(3600);
        Instant midday = w.clock.instant();
        w.passengers.record("BUS010", ev("b", "ENTRY"), "BROWSER", "admin");
        w.passengers.record("BUS011", ev("c", "ENTRY"), "BROWSER", "admin");
        w.passengers.record("BUS010", ev("d", "EXIT"), "BROWSER", "admin");
        assertEquals(2, w.activity.search("BUS010", "ENTRY", null, null, 100).size());
        assertEquals(1, w.activity.search("BUS010", "exit", null, null, 100).size());
        assertEquals(1, w.activity.search("BUS011", "ENTRY", null, null, 100).size());
        assertEquals(1, w.activity.search("BUS010", "ENTRY", t0, midday.minusSeconds(1), 100).size());
        assertEquals(1, w.activity.search("BUS010", "ENTRY", midday, null, 100).size());
        assertEquals(0, w.activity.search("BUS010", "ENTRY", midday.plusSeconds(100), null, 100).size());
        var all = w.activity.search(null, null, null, null, 1000);
        assertTrue(all.size() >= 6);
        for (int i = 1; i < all.size(); i++) assertFalse(all.get(i).createdAt().isAfter(all.get(i - 1).createdAt()));
        assertEquals(3, w.activity.search(null, null, null, null, 3).size());
    }

    // ------------------------------------------------------------------ login
    private AuthService auth() {
        PasswordEncoder encoder = new PasswordEncoder() {
            public String encode(CharSequence raw) { return "hash:" + raw; }
            public boolean matches(CharSequence raw, String encoded) { return encoded.equals("hash:" + raw); }
        };
        TokenIssuer tokens = new TokenIssuer() {
            public String create(String user, String role) { return "token-" + user + "-" + role; }
            public long expireSeconds() { return 28800; }
        };
        AppUser admin = new AppUser();
        admin.username = "admin";
        admin.passwordHash = "hash:secret";
        admin.role = "ADMIN";
        w.userRepo.save(admin);
        AppUser viewer = new AppUser();
        viewer.username = "viewer";
        viewer.passwordHash = "hash:view";
        viewer.role = "VIEWER";
        viewer.enabled = false;
        w.userRepo.save(viewer);
        return new AuthService(w.userRepo, encoder, tokens, w.props, w.clock);
    }

    @Test
    void loginReturnsTheRoleAndRejectsWrongOrDisabledAccounts() {
        AuthService a = auth();
        var t = a.login("admin", "secret");
        assertEquals("admin", t.role());
        assertEquals("token-admin-ADMIN", t.accessToken());
        Check.status(401, () -> a.login("admin", "wrong"));
        Check.status(401, () -> a.login("nobody", "secret"));
        Check.status(401, () -> a.login("viewer", "view"));
        Check.status(401, () -> a.login(null, null));
    }

    @Test
    void tooManyWrongPasswordsLockTheAccountForAWhile() {
        AuthService a = auth();
        for (int i = 0; i < 5; i++) Check.status(401, () -> a.login("admin", "wrong"));
        Check.status(429, () -> a.login("admin", "secret"));
        w.clock.advance(301);
        assertEquals("admin", a.login("admin", "secret").role());
        Map<String, Integer> unused = Map.of();
        assertTrue(unused.isEmpty());
    }
}
