package com.smartbus.service;

import com.smartbus.domain.Bus;
import com.smartbus.domain.RouteEntity;
import com.smartbus.domain.Stop;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.RouteBus;
import com.smartbus.dto.Views.RouteView;
import com.smartbus.dto.Views.StopView;
import com.smartbus.error.ApiException;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.RouteRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RouteService {
    private final RouteRepository routes;
    private final BusRepository buses;
    private final ActivityService activity;
    private final ViewFactory views;
    private final Clock clock;

    public RouteService(RouteRepository routes, BusRepository buses, ActivityService activity, ViewFactory views, Clock clock) {
        this.routes = routes;
        this.buses = buses;
        this.activity = activity;
        this.views = views;
        this.clock = clock;
    }

    private static List<Stop> toStops(List<Dto.StopDto> in) {
        List<Stop> out = new ArrayList<>();
        for (Dto.StopDto s : in) out.add(new Stop(s.name().trim(), s.lat(), s.lon()));
        return out;
    }

    @Transactional
    public RouteView create(Dto.RouteIn in, String actor) {
        if (in == null) throw ApiException.invalid("Request body is missing");
        String id = Validate.optionalId("route_id", in.routeId());
        if (id == null) throw ApiException.invalid("route_id is required (letters, digits, - or _)");
        String name = Validate.text("name", in.name(), 100, true);
        Validate.stops(in.stops());
        if (routes.existsById(id)) throw ApiException.conflict("A route with this ID already exists");
        RouteEntity r = new RouteEntity();
        r.routeId = id;
        r.name = name;
        r.stops = toStops(in.stops());
        r.createdAt = clock.instant();
        r.updatedAt = r.createdAt;
        routes.save(r);
        activity.log(null, "ROUTE_CHANGED", "Route " + id + " (" + name + ") created with " + r.stops.size() + " stops", null, actor);
        return view(r);
    }

    @Transactional
    public RouteView update(String routeId, Dto.RouteUpdate in, String actor) {
        RouteEntity r = routes.findById(routeId).orElseThrow(() -> ApiException.notFound("Route not found"));
        if (in == null) throw ApiException.invalid("Request body is missing");
        r.name = Validate.text("name", in.name(), 100, true);
        Validate.stops(in.stops());
        r.stops.clear();
        r.stops.addAll(toStops(in.stops()));
        r.updatedAt = clock.instant();
        routes.save(r);
        activity.log(null, "ROUTE_CHANGED", "Route " + routeId + " updated (" + r.stops.size() + " stops)", null, actor);
        return view(r);
    }

    @Transactional
    public void delete(String routeId, String actor) {
        if (!routes.existsById(routeId)) throw ApiException.notFound("Route not found");
        List<String> used = buses.findByRouteId(routeId).stream().map(b -> b.busNumber).toList();
        if (!used.isEmpty()) throw ApiException.conflict("Route is still used by: " + String.join(", ", used) + ". Move those buses to another route first.");
        routes.deleteById(routeId);
        activity.log(null, "ROUTE_CHANGED", "Route " + routeId + " deleted", null, actor);
    }

    @Transactional(readOnly = true)
    public List<RouteView> list() {
        return routes.findAll().stream().sorted(Comparator.comparing((RouteEntity r) -> r.routeId)).map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public RouteView get(String routeId) {
        return view(routes.findById(routeId).orElseThrow(() -> ApiException.notFound("Route not found")));
    }

    private RouteView view(RouteEntity r) {
        Instant now = clock.instant();
        List<StopView> stops = r.stops.stream().map(s -> new StopView(s.name, s.lat, s.lon)).toList();
        List<List<Double>> path = r.stops.stream().map(s -> List.of(s.lat, s.lon)).toList();
        List<RouteBus> onRoute = new ArrayList<>();
        for (Bus b : buses.findByRouteId(r.routeId)) {
            onRoute.add(new RouteBus(b.busId, b.busNumber, b.passengers, views.occupancy(b).status(), views.isOnline(b, now)));
        }
        onRoute.sort(Comparator.comparing(RouteBus::busNumber));
        return new RouteView(r.routeId, r.name, stops, path, onRoute);
    }
}
