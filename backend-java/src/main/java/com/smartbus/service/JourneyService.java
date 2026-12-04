package com.smartbus.service;

import com.smartbus.domain.Bus;
import com.smartbus.domain.Journey;
import com.smartbus.dto.Views.JourneyView;
import com.smartbus.error.ApiException;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.JourneyRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A journey = one trip of a bus. Entries, exits and the peak load are recorded while it is active. */
@Service
public class JourneyService {
    private final JourneyRepository journeys;
    private final BusRepository buses;
    private final ActivityService activity;
    private final ViewFactory views;
    private final Clock clock;

    public JourneyService(JourneyRepository journeys, BusRepository buses, ActivityService activity, ViewFactory views, Clock clock) {
        this.journeys = journeys;
        this.buses = buses;
        this.activity = activity;
        this.views = views;
        this.clock = clock;
    }

    @Transactional
    public JourneyView start(String busId, String actor) {
        Bus bus = buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus not found"));
        if (journeys.findFirstByBusIdAndEndedAtIsNull(busId).isPresent()) throw ApiException.conflict("This bus already has a journey in progress. End it first.");
        Journey j = new Journey();
        j.busId = busId;
        j.routeId = bus.routeId;
        j.startedAt = clock.instant();
        j.startPassengers = bus.passengers;
        j.peakPassengers = bus.passengers;
        j.startedBy = actor;
        journeys.save(j);
        activity.log(busId, "JOURNEY_STARTED", "Journey started on " + (bus.routeId == null ? "no route" : "route " + bus.routeId) + " with " + bus.passengers + " passengers", bus.passengers, actor);
        views.broadcast(bus);
        return ViewFactory.journey(j);
    }

    @Transactional
    public JourneyView end(Long journeyId, String actor) {
        Journey j = journeys.findById(journeyId).orElseThrow(() -> ApiException.notFound("Journey not found"));
        if (j.endedAt != null) throw ApiException.conflict("This journey has already ended");
        Bus bus = buses.findById(j.busId).orElse(null);
        j.endedAt = clock.instant();
        j.endPassengers = bus == null ? null : bus.passengers;
        j.endedBy = actor;
        journeys.save(j);
        activity.log(j.busId, "JOURNEY_ENDED", "Journey ended: " + j.entries + " entered, " + j.exits + " left, peak " + j.peakPassengers + " passengers", j.endPassengers, actor);
        if (bus != null) views.broadcast(bus);
        return ViewFactory.journey(j);
    }

    @Transactional(readOnly = true)
    public List<JourneyView> list(String busId, int limit) {
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, 500)));
        List<Journey> rows = busId != null && !busId.isBlank() ? journeys.findByBusIdOrderByStartedAtDesc(busId, page) : journeys.findAllByOrderByStartedAtDesc(page);
        return rows.stream().map(ViewFactory::journey).toList();
    }
}
