package com.smartbus.web;

import com.smartbus.dto.Views.OccupancyConfig;
import com.smartbus.dto.Views.PublicBus;
import com.smartbus.service.BusService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Passenger app. No login, read only: bus number, route, location, passenger count and occupancy status. */
@RestController
@RequestMapping("/api/v1/public")
public class PublicController {
    private final BusService buses;

    public PublicController(BusService buses) {
        this.buses = buses;
    }

    @GetMapping("/buses")
    public List<PublicBus> list(@RequestParam(name = "q", required = false) String query) {
        return buses.publicList(query);
    }

    @GetMapping("/buses/{busId}")
    public PublicBus one(@PathVariable("busId") String busId) {
        return buses.publicOne(busId);
    }

    /** The Free / Less Crowded / Medium / Full ranges, so every screen shows the same numbers. */
    @GetMapping("/occupancy-config")
    public OccupancyConfig config(@RequestParam(name = "capacity", defaultValue = "0") int capacity) {
        return buses.occupancyConfig(capacity);
    }
}
