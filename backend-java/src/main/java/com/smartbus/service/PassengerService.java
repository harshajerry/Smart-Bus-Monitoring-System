package com.smartbus.service;

import com.smartbus.domain.Bus;
import com.smartbus.domain.Journey;
import com.smartbus.domain.PassengerEvent;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.EventResult;
import com.smartbus.dto.Views.HourPoint;
import com.smartbus.dto.Views.HourlyView;
import com.smartbus.dto.Views.PassengerEventView;
import com.smartbus.error.ApiException;
import com.smartbus.logic.OccupancyPolicy;
import com.smartbus.logic.TimeUtil;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.JourneyRepository;
import com.smartbus.repo.PassengerEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Passenger counting rules. The SERVER owns the count:
 *  - ENTRY adds one, EXIT removes one, never above capacity, never below zero;
 *  - the same event_id is stored once (a repeated request cannot count twice);
 *  - refused events are kept in the history and logged.
 */
@Service
public class PassengerService {
    private final BusRepository buses;
    private final PassengerEventRepository events;
    private final JourneyRepository journeys;
    private final AlertService alerts;
    private final ActivityService activity;
    private final PresenceService presence;
    private final ViewFactory views;
    private final OccupancyPolicy policy;
    private final Clock clock;

    public PassengerService(BusRepository buses, PassengerEventRepository events, JourneyRepository journeys, AlertService alerts,
                            ActivityService activity, PresenceService presence, ViewFactory views, OccupancyPolicy policy, Clock clock) {
        this.buses = buses;
        this.events = events;
        this.journeys = journeys;
        this.alerts = alerts;
        this.activity = activity;
        this.presence = presence;
        this.views = views;
        this.policy = policy;
        this.clock = clock;
    }

    private Bus load(String busId) {
        return buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus " + busId + " is not registered"));
    }

    @Transactional
    public EventResult record(String busId, Dto.PassengerEventIn in, String source, String actor) {
        Validate.passengerEvent(in);
        Bus bus = load(busId);
        Instant now = clock.instant();
        if (events.existsByBusIdAndEventUuid(busId, in.eventId())) {
            return new EventResult(false, true, "DUPLICATE", views.bus(bus));
        }
        String type = in.type().toUpperCase();
        Instant occurred = TimeUtil.parse(in.occurredAt());
        if (occurred == null || occurred.isAfter(now.plusSeconds(60))) occurred = now;

        String statusBefore = policy.status(bus.passengers, bus.capacity);
        boolean applied = true;
        String reason = null;
        if (type.equals("ENTRY")) {
            if (bus.passengers >= bus.capacity) { applied = false; reason = "BUS_FULL"; }
            else { bus.passengers++; bus.entered++; }
        } else {
            if (bus.passengers <= 0) { applied = false; reason = "BUS_EMPTY"; }
            else { bus.passengers--; bus.exited++; }
        }

        Journey journey = journeys.findFirstByBusIdAndEndedAtIsNull(busId).orElse(null);
        PassengerEvent ev = new PassengerEvent();
        ev.busId = busId;
        ev.eventUuid = in.eventId();
        ev.eventType = type;
        ev.applied = applied;
        ev.rejectReason = reason;
        ev.trackId = in.trackId();
        ev.confidence = in.confidence();
        ev.countAfter = bus.passengers;
        ev.occurredAt = occurred;
        ev.createdAt = now;
        ev.source = source;
        ev.actor = actor;
        if (applied && journey != null) {
            ev.journeyId = journey.id;
            if (type.equals("ENTRY")) journey.entries++; else journey.exits++;
            journey.peakPassengers = Math.max(journey.peakPassengers, bus.passengers);
            journeys.save(journey);
        }
        events.save(ev);

        bus.lastCountAt = now;
        bus.updatedAt = now;
        presence.seen(bus, now);
        buses.save(bus);

        String who = (in.trackId() != null ? "Person #" + in.trackId() : "A person")
                + (in.confidence() != null ? " (confidence " + Math.round(in.confidence() * 100) + "%)" : "");
        String inside = " - inside " + bus.passengers + "/" + bus.capacity;
        if (applied) {
            activity.log(busId, type, who + (type.equals("ENTRY") ? " entered" : " left") + inside, bus.passengers, actor);
        } else if (type.equals("ENTRY")) {
            activity.log(busId, "ENTRY_REJECTED", who + " crossed the line but the bus is already full (" + bus.capacity + "/" + bus.capacity + "): count not increased", bus.passengers, actor);
            alerts.raise(busId, "capacity_reached", "critical", "Bus " + bus.busNumber + " is at maximum capacity (" + bus.capacity + "): extra entry ignored");
        } else {
            activity.log(busId, "EXIT_REJECTED", who + " crossed the line but the count is already 0: count not decreased (check the camera setup)", bus.passengers, actor);
        }
        syncStatus(bus, statusBefore);
        BusView view = views.bus(bus);
        views.broadcast(bus);
        return new EventResult(applied, false, reason, view);
    }

    /** Operator correction of the passenger count (camera missed someone, or start from a known number). */
    @Transactional
    public BusView adjust(String busId, Dto.CountAdjustment in, String actor) {
        Bus bus = load(busId);
        if (in == null) throw ApiException.invalid("Request body is missing");
        int target = Validate.requireInt("passengers", in.passengers(), 0, bus.capacity);
        Instant now = clock.instant();
        String statusBefore = policy.status(bus.passengers, bus.capacity);
        int before = bus.passengers;
        bus.passengers = target;
        if (Boolean.TRUE.equals(in.resetTotals())) { bus.entered = 0; bus.exited = 0; }
        bus.lastCountAt = now;
        bus.updatedAt = now;
        presence.seen(bus, now);
        buses.save(bus);

        PassengerEvent ev = new PassengerEvent();
        ev.busId = busId;
        ev.eventUuid = "adjust-" + UUID.randomUUID();
        ev.eventType = "ADJUST";
        ev.applied = true;
        ev.countAfter = target;
        ev.occurredAt = now;
        ev.createdAt = now;
        ev.source = "OPERATOR";
        ev.actor = actor;
        Journey journey = journeys.findFirstByBusIdAndEndedAtIsNull(busId).orElse(null);
        if (journey != null) {
            ev.journeyId = journey.id;
            journey.peakPassengers = Math.max(journey.peakPassengers, target);
            journeys.save(journey);
        }
        events.save(ev);
        String why = in.reason() == null || in.reason().isBlank() ? "" : " (" + in.reason().trim() + ")";
        activity.log(busId, "COUNT_ADJUSTED", "Passenger count changed from " + before + " to " + target + why, target, actor);
        syncStatus(bus, statusBefore);
        BusView view = views.bus(bus);
        views.broadcast(bus);
        return view;
    }

    /** Opens / closes the "bus full" alerts and logs status changes. */
    private void syncStatus(Bus bus, String statusBefore) {
        String now = policy.status(bus.passengers, bus.capacity);
        if (!now.equals(statusBefore)) {
            activity.log(bus.busId, "STATUS_CHANGED", "Occupancy status changed: " + OccupancyPolicy.label(statusBefore) + " -> "
                    + OccupancyPolicy.label(now) + " (" + bus.passengers + "/" + bus.capacity + ")", bus.passengers, null);
        }
        if (now.equals("full")) {
            alerts.raise(bus.busId, "bus_full", "warning", "Bus " + bus.busNumber + " is full: " + bus.passengers + "/" + bus.capacity + " passengers");
        } else {
            alerts.resolve(bus.busId, "bus_full", "Bus " + bus.busNumber + " is no longer full (" + bus.passengers + "/" + bus.capacity + ")");
        }
        if (bus.passengers < bus.capacity) {
            alerts.resolve(bus.busId, "capacity_reached", "Bus " + bus.busNumber + " has free seats again");
        }
    }

    @Transactional(readOnly = true)
    public List<PassengerEventView> history(String busId, Instant from, Instant to, int limit) {
        load(busId);
        Instant f = from != null ? from : clock.instant().minus(24, ChronoUnit.HOURS);
        Instant t = to != null ? to : clock.instant().plusSeconds(120);
        List<PassengerEvent> rows = new ArrayList<>(events.findByBusIdAndOccurredAtBetweenOrderByOccurredAtDesc(busId, f, t, PageRequest.of(0, Math.max(1, Math.min(limit, 5000)))));
        Collections.reverse(rows);
        return rows.stream().map(e -> new PassengerEventView(e.id, e.eventType, e.applied, e.rejectReason, e.trackId, e.confidence,
                e.countAfter, e.occurredAt, e.source)).toList();
    }

    /** Entries, exits and peak occupancy per hour (from the stored passenger events). */
    @Transactional(readOnly = true)
    public HourlyView hourly(String busId, String routeId, int hours) {
        int h = Math.max(1, Math.min(hours, 720));
        List<String> ids;
        if (busId != null && !busId.isBlank()) { load(busId); ids = List.of(busId); }
        else if (routeId != null && !routeId.isBlank()) ids = buses.findByRouteId(routeId).stream().map(b -> b.busId).toList();
        else ids = buses.findAll().stream().map(b -> b.busId).toList();
        Instant to = clock.instant().plusSeconds(120);
        Instant from = clock.instant().minus(h, ChronoUnit.HOURS);
        Map<Instant, List<PassengerEvent>> buckets = new TreeMap<>();
        for (String id : ids) {
            for (PassengerEvent e : events.findByBusIdAndOccurredAtBetweenOrderByOccurredAtDesc(id, from, to, PageRequest.of(0, 20000))) {
                if (e.applied) buckets.computeIfAbsent(e.occurredAt.truncatedTo(ChronoUnit.HOURS), k -> new ArrayList<>()).add(e);
            }
        }
        List<HourPoint> points = new ArrayList<>();
        for (Map.Entry<Instant, List<PassengerEvent>> en : buckets.entrySet()) {
            List<PassengerEvent> l = en.getValue();
            int in = (int) l.stream().filter(e -> e.eventType.equals("ENTRY")).count();
            int out = (int) l.stream().filter(e -> e.eventType.equals("EXIT")).count();
            int peak = l.stream().mapToInt(e -> e.countAfter).max().orElse(0);
            double avg = Math.round(l.stream().mapToInt(e -> e.countAfter).average().orElse(0) * 10) / 10.0;
            points.add(new HourPoint(en.getKey().toString(), in, out, peak, avg));
        }
        String peakHour = points.stream().max(Comparator.comparingInt(HourPoint::entries)).map(HourPoint::hour).orElse(null);
        return new HourlyView(h, points, peakHour);
    }
}
