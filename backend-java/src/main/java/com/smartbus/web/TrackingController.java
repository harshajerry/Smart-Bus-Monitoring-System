package com.smartbus.web;

import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.ActivityView;
import com.smartbus.dto.Views.AlertView;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.CameraView;
import com.smartbus.dto.Views.EventResult;
import com.smartbus.dto.Views.GpsPoint;
import com.smartbus.dto.Views.HourlyView;
import com.smartbus.dto.Views.PassengerEventView;
import com.smartbus.logic.TimeUtil;
import com.smartbus.service.ActivityService;
import com.smartbus.service.AlertService;
import com.smartbus.service.CameraService;
import com.smartbus.service.ClientEventService;
import com.smartbus.service.GpsService;
import com.smartbus.service.PassengerService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Passenger counting, GPS, camera status, alerts and the activity log (dashboard side, JWT). */
@RestController
@RequestMapping("/api/v1")
public class TrackingController {
    private final PassengerService passengers;
    private final GpsService gps;
    private final CameraService camera;
    private final ClientEventService clientEvents;
    private final AlertService alerts;
    private final ActivityService activity;

    public TrackingController(PassengerService passengers, GpsService gps, CameraService camera, ClientEventService clientEvents,
                              AlertService alerts, ActivityService activity) {
        this.passengers = passengers;
        this.gps = gps;
        this.camera = camera;
        this.clientEvents = clientEvents;
        this.alerts = alerts;
        this.activity = activity;
    }

    // ---------------- passengers
    @PostMapping("/buses/{busId}/passenger-events")
    @ResponseStatus(HttpStatus.CREATED)
    public EventResult passengerEvent(@PathVariable("busId") String busId, @RequestBody Dto.PassengerEventIn body, Authentication auth) {
        return passengers.record(busId, body, "BROWSER", auth.getName());
    }

    @PostMapping("/buses/{busId}/count-adjustments")
    public BusView adjust(@PathVariable("busId") String busId, @RequestBody Dto.CountAdjustment body, Authentication auth) {
        return passengers.adjust(busId, body, auth.getName());
    }

    @GetMapping("/buses/{busId}/passenger-events")
    public List<PassengerEventView> passengerHistory(@PathVariable("busId") String busId,
                                                     @RequestParam(name = "from", required = false) String from,
                                                     @RequestParam(name = "to", required = false) String to,
                                                     @RequestParam(name = "limit", defaultValue = "1000") int limit) {
        return passengers.history(busId, TimeUtil.parse(from), TimeUtil.parse(to), limit);
    }

    @GetMapping("/analytics/hourly")
    public HourlyView hourly(@RequestParam(name = "bus_id", required = false) String busId,
                             @RequestParam(name = "route_id", required = false) String routeId,
                             @RequestParam(name = "hours", defaultValue = "24") int hours) {
        return passengers.hourly(busId, routeId, hours);
    }

    // ---------------- GPS
    @PostMapping("/buses/{busId}/gps")
    @ResponseStatus(HttpStatus.CREATED)
    public BusView gps(@PathVariable("busId") String busId, @RequestBody Dto.GpsIn body, Authentication auth) {
        return gps.record(busId, body, "BROWSER", auth.getName());
    }

    @GetMapping("/buses/{busId}/route-history")
    public List<GpsPoint> routeHistory(@PathVariable("busId") String busId,
                                       @RequestParam(name = "from", required = false) String from,
                                       @RequestParam(name = "to", required = false) String to,
                                       @RequestParam(name = "limit", defaultValue = "2000") int limit) {
        return gps.history(busId, TimeUtil.parse(from), TimeUtil.parse(to), limit);
    }

    @PostMapping("/buses/{busId}/events")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> clientEvent(@PathVariable("busId") String busId, @RequestBody Dto.ClientEventIn body, Authentication auth) {
        clientEvents.record(busId, body, auth.getName());
        return Map.of("success", true);
    }

    // ---------------- camera
    @PostMapping("/buses/{busId}/camera-status")
    public CameraView cameraStatus(@PathVariable("busId") String busId, @RequestBody Dto.CameraStatusIn body, Authentication auth) {
        return camera.report(busId, body, auth.getName());
    }

    @GetMapping("/buses/{busId}/camera-status")
    public CameraView cameraStatus(@PathVariable("busId") String busId) {
        return camera.get(busId);
    }

    // ---------------- alerts and activity
    @GetMapping("/alerts")
    public List<AlertView> alerts(@RequestParam(name = "bus_id", required = false) String busId,
                                  @RequestParam(name = "open_only", defaultValue = "false") boolean openOnly,
                                  @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return alerts.list(busId, openOnly, limit);
    }

    /** Filters: bus_id, type (e.g. ENTRY), from / to (ISO date-time or Unix seconds). */
    @GetMapping("/activity")
    public List<ActivityView> activity(@RequestParam(name = "bus_id", required = false) String busId,
                                       @RequestParam(name = "type", required = false) String type,
                                       @RequestParam(name = "from", required = false) String from,
                                       @RequestParam(name = "to", required = false) String to,
                                       @RequestParam(name = "limit", defaultValue = "200") int limit) {
        return activity.search(busId, type, TimeUtil.parse(from), TimeUtil.parse(to), limit);
    }
}
