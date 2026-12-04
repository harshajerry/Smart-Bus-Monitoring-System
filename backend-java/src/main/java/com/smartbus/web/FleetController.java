package com.smartbus.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.JourneyView;
import com.smartbus.dto.Views.RouteView;
import com.smartbus.service.BusService;
import com.smartbus.service.JourneyService;
import com.smartbus.service.RouteService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Fleet management: buses, routes, journeys. Reading = ADMIN or VIEWER; changing = ADMIN (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
public class FleetController {
    private final BusService buses;
    private final RouteService routes;
    private final JourneyService journeys;

    public FleetController(BusService buses, RouteService routes, JourneyService journeys) {
        this.buses = buses;
        this.routes = routes;
        this.journeys = journeys;
    }

    @PostMapping("/buses")
    @ResponseStatus(HttpStatus.CREATED)
    public BusView register(@RequestBody Dto.BusCreate body, Authentication auth) {
        return buses.register(body, auth.getName());
    }

    @GetMapping("/buses")
    public List<BusView> list(@RequestParam(name = "route_id", required = false) String routeId) {
        return buses.list(routeId);
    }

    @GetMapping("/buses/nearby")
    public List<Map<String, Object>> nearby(@RequestParam("lat") double lat, @RequestParam("lon") double lon,
                                            @RequestParam(name = "radius_m", defaultValue = "500") double radiusM) {
        return buses.nearby(lat, lon, radiusM);
    }

    @GetMapping("/buses/{busId}")
    public BusView one(@PathVariable("busId") String busId) {
        return buses.get(busId);
    }

    @PatchMapping("/buses/{busId}")
    public BusView update(@PathVariable("busId") String busId, @RequestBody JsonNode body, Authentication auth) {
        return buses.update(busId, body, auth.getName());
    }

    @DeleteMapping("/buses/{busId}")
    public Map<String, Object> delete(@PathVariable("busId") String busId, Authentication auth) {
        buses.delete(busId, auth.getName());
        return Map.of("success", true);
    }

    /** Creates (or replaces) the key used by a GPS phone / module of this bus. Shown only once. */
    @PostMapping("/buses/{busId}/device-key")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> deviceKey(@PathVariable("busId") String busId, Authentication auth) {
        return buses.createDeviceKey(busId, auth.getName());
    }

    // ---------------- routes
    @GetMapping("/routes")
    public List<RouteView> routes() {
        return routes.list();
    }

    @GetMapping("/routes/{routeId}")
    public RouteView route(@PathVariable("routeId") String routeId) {
        return routes.get(routeId);
    }

    @PostMapping("/routes")
    @ResponseStatus(HttpStatus.CREATED)
    public RouteView createRoute(@RequestBody Dto.RouteIn body, Authentication auth) {
        return routes.create(body, auth.getName());
    }

    @PutMapping("/routes/{routeId}")
    public RouteView updateRoute(@PathVariable("routeId") String routeId, @RequestBody Dto.RouteUpdate body, Authentication auth) {
        return routes.update(routeId, body, auth.getName());
    }

    @DeleteMapping("/routes/{routeId}")
    public Map<String, Object> deleteRoute(@PathVariable("routeId") String routeId, Authentication auth) {
        routes.delete(routeId, auth.getName());
        return Map.of("success", true);
    }

    // ---------------- journeys
    @PostMapping("/buses/{busId}/journeys/start")
    @ResponseStatus(HttpStatus.CREATED)
    public JourneyView startJourney(@PathVariable("busId") String busId, Authentication auth) {
        return journeys.start(busId, auth.getName());
    }

    @PostMapping("/journeys/{journeyId}/end")
    public JourneyView endJourney(@PathVariable("journeyId") Long journeyId, Authentication auth) {
        return journeys.end(journeyId, auth.getName());
    }

    @GetMapping("/journeys")
    public List<JourneyView> journeys(@RequestParam(name = "bus_id", required = false) String busId,
                                      @RequestParam(name = "limit", defaultValue = "100") int limit) {
        return journeys.list(busId, limit);
    }
}
