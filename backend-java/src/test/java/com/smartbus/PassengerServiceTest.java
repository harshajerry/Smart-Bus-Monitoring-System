package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.EventResult;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PassengerServiceTest {
    private World w;
    private int seq;

    @BeforeEach
    void setUp() {
        w = new World();
        seq = 0;
        w.addBus("BUS001", "KA-01-F-1001", null, 50);
    }

    private EventResult send(String type) {
        return send(type, "ev-" + (++seq), 7, 0.85);
    }

    private EventResult send(String type, String eventId, Integer track, Double confidence) {
        w.clock.advance(1); // real events always have different times
        return w.passengers.record("BUS001", new Dto.PassengerEventIn(eventId, type, track, confidence, null), "BROWSER", "admin");
    }

    private void enter(int n) { for (int i = 0; i < n; i++) send("ENTRY"); }

    @Test
    void entryAddsOnePassengerAndExitRemovesOne() {
        EventResult in = send("ENTRY");
        assertTrue(in.accepted());
        assertEquals(1, in.bus().occupancy().passengers());
        assertEquals(49, in.bus().occupancy().availableSeats());
        assertEquals(1, in.bus().occupancy().entered());
        EventResult out = send("EXIT");
        assertEquals(0, out.bus().occupancy().passengers());
        assertEquals(1, out.bus().occupancy().exited());
    }

    @Test
    void countNeverGoesBelowZero() {
        EventResult r = send("EXIT");
        assertFalse(r.accepted());
        assertEquals("BUS_EMPTY", r.reason());
        assertEquals(0, w.bus("BUS001").passengers);
        assertEquals(0, w.bus("BUS001").exited);
        assertEquals(1, w.activityOf("BUS001", "EXIT_REJECTED").size());
    }

    @Test
    void countNeverExceedsCapacity() {
        enter(50);
        assertEquals(50, w.bus("BUS001").passengers);
        EventResult r = send("ENTRY");
        assertFalse(r.accepted());
        assertEquals("BUS_FULL", r.reason());
        assertEquals(50, r.bus().occupancy().passengers());
        assertEquals(50, w.bus("BUS001").entered);
        assertEquals(1, w.activityOf("BUS001", "ENTRY_REJECTED").size());
        assertEquals(1, w.alerts.list("BUS001", true, 20).stream().filter(a -> a.kind().equals("capacity_reached")).count());
        send("EXIT");
        assertEquals(0, w.alerts.list("BUS001", true, 20).stream().filter(a -> a.kind().equals("capacity_reached")).count());
    }

    @Test
    void theSameCrossingSentTwiceIsCountedOnce() {
        EventResult first = send("ENTRY", "same-id", 3, 0.9);
        EventResult again = send("ENTRY", "same-id", 3, 0.9);
        EventResult third = send("ENTRY", "same-id", 3, 0.9);
        assertTrue(first.accepted());
        assertFalse(again.accepted());
        assertTrue(again.duplicate());
        assertTrue(third.duplicate());
        assertEquals(1, w.bus("BUS001").passengers);
        assertEquals(1, w.bus("BUS001").entered);
        assertEquals(1, w.activityOf("BUS001", "ENTRY").size());
    }

    @Test
    void personWhoTurnsAroundIsCountedInAndOutSoTheNetCountIsZero() {
        send("ENTRY", "a", 5, 0.8);
        send("EXIT", "b", 5, 0.8);
        assertEquals(0, w.bus("BUS001").passengers);
        assertEquals(1, w.bus("BUS001").entered);
        assertEquals(1, w.bus("BUS001").exited);
    }

    @Test
    void entryAndExitAreDistinguishedByTheEventType() {
        enter(5);
        send("EXIT");
        send("exit");
        assertEquals(3, w.bus("BUS001").passengers);
        assertEquals(5, w.bus("BUS001").entered);
        assertEquals(2, w.bus("BUS001").exited);
    }

    @Test
    void statusFollowsTheSpecificationCategories() {
        assertEquals("free", w.buses.get("BUS001").occupancy().status());
        enter(12);
        assertEquals("free", w.buses.get("BUS001").occupancy().status());
        enter(1);
        assertEquals("less", w.buses.get("BUS001").occupancy().status());
        enter(12);
        assertEquals(25, w.bus("BUS001").passengers);
        assertEquals("less", w.buses.get("BUS001").occupancy().status());
        enter(1);
        assertEquals("medium", w.buses.get("BUS001").occupancy().status());
        enter(11);
        assertEquals(37, w.bus("BUS001").passengers);
        assertEquals("medium", w.buses.get("BUS001").occupancy().status());
        enter(1);
        BusView full = w.buses.get("BUS001");
        assertEquals("full", full.occupancy().status());
        assertEquals("Full", full.occupancy().statusLabel());
        assertEquals(76.0, full.occupancy().percent(), 0.001);
        assertEquals(12, full.occupancy().availableSeats());
        assertEquals(1, w.alerts.list("BUS001", true, 20).stream().filter(a -> a.kind().equals("bus_full")).count());
        send("EXIT");
        assertEquals("medium", w.buses.get("BUS001").occupancy().status());
        assertEquals(0, w.alerts.list("BUS001", true, 20).stream().filter(a -> a.kind().equals("bus_full")).count());
        assertTrue(w.activityOf("BUS001", "ALERT_RESOLVED").size() >= 1);
        assertTrue(w.activityOf("BUS001", "STATUS_CHANGED").size() >= 4);
    }

    @Test
    void trackIdAndConfidenceAreStoredAndShownInTheActivityLog() {
        send("ENTRY", "x1", 42, 0.91);
        String message = w.activityOf("BUS001", "ENTRY").get(0).message();
        assertTrue(message.contains("Person #42"), message);
        assertTrue(message.contains("91%"), message);
        assertEquals(42, w.passengers.history("BUS001", null, null, 10).get(0).trackId());
    }

    @Test
    void invalidEventsAreRejected() {
        Check.status(422, () -> send("JUMP", "e1", 1, 0.5));
        Check.status(422, () -> send("ENTRY", "e2", 1, 1.5));
        Check.status(422, () -> send("ENTRY", "e3", -4, 0.5));
        Check.status(422, () -> send("ENTRY", " ", 1, 0.5));
        Check.status(404, () -> w.passengers.record("NOPE", new Dto.PassengerEventIn("e4", "ENTRY", 1, 0.5, null), "BROWSER", "admin"));
        assertEquals(0, w.bus("BUS001").passengers);
    }

    @Test
    void operatorCanCorrectTheCountWithinLimits() {
        BusView v = w.passengers.adjust("BUS001", new Dto.CountAdjustment(20, false, "camera missed a group"), "admin");
        assertEquals(20, v.occupancy().passengers());
        assertTrue(w.activityOf("BUS001", "COUNT_ADJUSTED").get(0).message().contains("camera missed a group"));
        Check.status(422, () -> w.passengers.adjust("BUS001", new Dto.CountAdjustment(51, false, null), "admin"));
        Check.status(422, () -> w.passengers.adjust("BUS001", new Dto.CountAdjustment(-1, false, null), "admin"));
        enter(2);
        BusView reset = w.passengers.adjust("BUS001", new Dto.CountAdjustment(0, true, "new trip"), "admin");
        assertEquals(0, reset.occupancy().entered());
        assertEquals(0, reset.occupancy().exited());
    }

    @Test
    void journeyRecordsEntriesExitsAndPeak() {
        w.journeys.start("BUS001", "admin");
        enter(3);
        send("EXIT");
        var active = w.buses.get("BUS001").activeJourney();
        assertNotNull(active);
        assertEquals(3, active.entries());
        assertEquals(1, active.exits());
        assertEquals(3, active.peakPassengers());
        var ended = w.journeys.end(active.id(), "admin");
        assertEquals(2, ended.endPassengers());
        assertFalse(ended.active());
        Check.status(409, () -> w.journeys.end(active.id(), "admin"));
    }

    @Test
    void historyIsChronologicalAndAnalyticsGroupsByHour() {
        enter(3);
        w.clock.advance(3600);
        enter(2);
        send("EXIT");
        var history = w.passengers.history("BUS001", null, null, 100);
        assertEquals(6, history.size());
        assertEquals(1, history.get(0).countAfter());
        assertEquals(4, history.get(5).countAfter());
        var hourly = w.passengers.hourly("BUS001", null, 24);
        assertEquals(2, hourly.points().size());
        assertEquals(3, hourly.points().get(0).entries());
        assertEquals(2, hourly.points().get(1).entries());
        assertEquals(1, hourly.points().get(1).exits());
        assertEquals(5, hourly.points().get(1).peak());
    }

    @Test
    void everyCountChangeIsPushedLiveAndAdminAndPassengerViewsAgree() {
        int before = w.live.busViews.size();      // registering the bus already pushed one update
        enter(30);
        assertEquals(30, w.live.busViews.size() - before);
        var admin = w.live.busViews.get(w.live.busViews.size() - 1);
        var pub = w.live.publicViews.get(w.live.publicViews.size() - 1);
        assertEquals(admin.occupancy().passengers(), pub.passengers());
        assertEquals(admin.occupancy().status(), pub.status());
        assertEquals(admin.occupancy().availableSeats(), pub.availableSeats());
        assertEquals(admin.occupancy().percent(), pub.percent(), 0.0001);
        assertEquals("medium", pub.status());
        List<String> logged = w.live.activities.stream().map(a -> a.kind()).toList();
        assertTrue(logged.contains("ENTRY"));
    }

    @Test
    void countingMarksTheBusOnlineAndRecordsTheLastCountTime() {
        assertFalse(w.buses.get("BUS001").online());
        enter(1);
        BusView v = w.buses.get("BUS001");
        assertTrue(v.online());
        assertNotNull(v.lastCountAt());
        assertEquals(w.clock.instant(), v.lastCountAt());
    }
}
