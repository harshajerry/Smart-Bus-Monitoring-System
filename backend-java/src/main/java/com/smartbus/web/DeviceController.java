package com.smartbus.web;

import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.EventResult;
import com.smartbus.service.GpsService;
import com.smartbus.service.PassengerService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * For GPS devices / tracker apps / counting hardware. Authenticated with the key of ONE bus (header X-Device-Key,
 * or ?key=... on these URLs only); the device can only ever write to its own bus.
 */
@RestController
@RequestMapping("/api/v1/device")
public class DeviceController {
    private final GpsService gps;
    private final PassengerService passengers;

    public DeviceController(GpsService gps, PassengerService passengers) {
        this.gps = gps;
        this.passengers = passengers;
    }

    @PostMapping("/gps")
    @ResponseStatus(HttpStatus.CREATED)
    public BusView gpsPost(@RequestBody Dto.GpsIn body, Authentication device) {
        return gps.record(device.getName(), body, "DEVICE", "device");
    }

    /** For tracker apps that can only call a URL, e.g. GPSLogger: ...?lat=%LAT&lon=%LON&acc=%ACC&speed=%SPD&time=%TIMESTAMP&key=... (speed in m/s) */
    @GetMapping("/gps")
    @ResponseStatus(HttpStatus.CREATED)
    public BusView gpsGet(@RequestParam("lat") Double lat, @RequestParam("lon") Double lon,
                          @RequestParam(name = "acc", required = false) Double accuracy,
                          @RequestParam(name = "speed", required = false) Double speedMps,
                          @RequestParam(name = "time", required = false) String time,
                          @RequestParam(name = "simulated", defaultValue = "false") boolean simulated,
                          Authentication device) {
        return gps.record(device.getName(), new Dto.GpsIn(lat, lon, accuracy, null, speedMps, time, simulated), "DEVICE", "device");
    }

    @PostMapping("/passenger-events")
    @ResponseStatus(HttpStatus.CREATED)
    public EventResult passengerEvent(@RequestBody Dto.PassengerEventIn body, Authentication device) {
        return passengers.record(device.getName(), body, "DEVICE", "device");
    }
}
