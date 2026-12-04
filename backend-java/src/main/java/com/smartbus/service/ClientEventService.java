package com.smartbus.service;

import com.smartbus.domain.Bus;
import com.smartbus.dto.Dto;
import com.smartbus.error.ApiException;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Events the browser reports about its own GPS (started, stopped, permission denied, recovered). */
@Service
public class ClientEventService {
    private final BusRepository buses;
    private final ActivityService activity;
    private final AlertService alerts;

    public ClientEventService(BusRepository buses, ActivityService activity, AlertService alerts) {
        this.buses = buses;
        this.activity = activity;
        this.alerts = alerts;
    }

    @Transactional
    public void record(String busId, Dto.ClientEventIn in, String actor) {
        Bus bus = buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus not found"));
        if (in == null || in.type() == null || !Validate.CLIENT_EVENTS.contains(in.type().toUpperCase())) {
            throw ApiException.invalid("type must be one of " + Validate.CLIENT_EVENTS);
        }
        String type = in.type().toUpperCase();
        String msg = Validate.text("message", in.message(), 250, false);
        switch (type) {
            case "GPS_STARTED": activity.log(busId, type, msg != null ? msg : "GPS tracking started", null, actor); break;
            case "GPS_STOPPED": activity.log(busId, type, msg != null ? msg : "GPS tracking stopped", null, actor); break;
            case "GPS_ERROR":
                activity.log(busId, type, "GPS problem: " + (msg != null ? msg : "unknown"), null, actor);
                alerts.raise(busId, "gps_error", "warning", "GPS problem on bus " + bus.busNumber + ": " + (msg != null ? msg : "unknown"));
                break;
            case "GPS_RECOVERED":
                activity.log(busId, type, msg != null ? msg : "GPS working again", null, actor);
                alerts.resolve(busId, "gps_error", "GPS is working again on bus " + bus.busNumber);
                break;
            default: activity.log(busId, type, msg != null ? msg : "Note", null, actor);
        }
    }
}
