package com.smartbus.service;

import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import com.smartbus.domain.CameraStatus;
import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.CameraView;
import com.smartbus.error.ApiException;
import com.smartbus.logic.Validate;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.CameraStatusRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Camera / tracking status sent by the browser every few seconds (a heartbeat). No heartbeat = camera lost. */
@Service
public class CameraService {
    private final BusRepository buses;
    private final CameraStatusRepository cameras;
    private final AlertService alerts;
    private final ActivityService activity;
    private final PresenceService presence;
    private final ViewFactory views;
    private final AppProps props;
    private final Clock clock;

    public CameraService(BusRepository buses, CameraStatusRepository cameras, AlertService alerts, ActivityService activity,
                         PresenceService presence, ViewFactory views, AppProps props, Clock clock) {
        this.buses = buses;
        this.cameras = cameras;
        this.alerts = alerts;
        this.activity = activity;
        this.presence = presence;
        this.views = views;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public CameraView report(String busId, Dto.CameraStatusIn in, String actor) {
        if (in == null || in.state() == null) throw ApiException.invalid("state is required");
        String state = in.state().toUpperCase();
        if (!Validate.CAMERA_STATES.contains(state)) throw ApiException.invalid("state must be one of " + Validate.CAMERA_STATES);
        Validate.range("fps", in.fps(), 0, 1000);
        Validate.range("avg_confidence", in.avgConfidence(), 0, 1);
        Validate.intRange("people_visible", in.peopleVisible(), 0, 500);
        Bus bus = buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus " + busId + " is not registered"));
        Instant now = clock.instant();
        CameraStatus cs = cameras.findById(busId).orElseGet(() -> {
            CameraStatus c = new CameraStatus();
            c.busId = busId;
            return c;
        });
        String prev = cs.state;
        cs.state = state;
        cs.detectionState = Validate.text("detection_state", in.detectionState(), 20, false);
        cs.fps = in.fps();
        cs.avgConfidence = in.avgConfidence();
        cs.peopleVisible = in.peopleVisible();
        cs.errorMessage = Validate.text("error", in.error(), 300, false);
        cs.lastHeartbeat = now;
        cs.updatedAt = now;
        cameras.save(cs);

        boolean changed = !state.equals(prev);
        boolean wasBad = "LOST".equals(prev) || "DISCONNECTED".equals(prev) || "ERROR".equals(prev);
        if (changed) {
            switch (state) {
                case "RUNNING":
                    activity.log(busId, wasBad ? "CAMERA_RECONNECTED" : "CAMERA_STARTED",
                            wasBad ? "Camera reconnected - tracking is running again" : "Camera started - people tracking is running", null, actor);
                    alerts.resolve(busId, "camera_lost", "Camera on bus " + bus.busNumber + " is working again");
                    break;
                case "STOPPED":
                    activity.log(busId, "CAMERA_STOPPED", "Camera stopped by the operator - passengers are NOT being counted", null, actor);
                    alerts.resolve(busId, "camera_lost", "Camera on bus " + bus.busNumber + " was stopped by the operator");
                    break;
                case "DISCONNECTED":
                case "ERROR":
                    String why = cs.errorMessage == null ? state.toLowerCase() : cs.errorMessage;
                    activity.log(busId, state.equals("ERROR") ? "CAMERA_ERROR" : "CAMERA_DISCONNECTED", "Camera problem: " + why, null, actor);
                    alerts.raise(busId, "camera_lost", "warning", "Camera problem on bus " + bus.busNumber + ": " + why);
                    break;
                default:
                    break;
            }
        }
        presence.seen(bus, now);
        bus.updatedAt = now;
        buses.save(bus);
        views.broadcast(bus);
        return views.camera(busId, now);
    }

    @Transactional(readOnly = true)
    public CameraView get(String busId) {
        buses.findById(Validate.busId(busId)).orElseThrow(() -> ApiException.notFound("Bus not found"));
        return views.camera(busId, clock.instant());
    }

    /** Scheduled: a camera that says RUNNING but has sent no heartbeat for a while is lost (tab closed, frozen, offline). */
    @Transactional
    public int checkLost() {
        Instant now = clock.instant();
        int n = 0;
        for (CameraStatus cs : cameras.findAll()) {
            if (!"RUNNING".equals(cs.state) || cs.lastHeartbeat == null) continue;
            long age = Duration.between(cs.lastHeartbeat, now).getSeconds();
            if (age <= props.cameraLostSeconds()) continue;
            cs.state = "LOST";
            cs.updatedAt = now;
            cameras.save(cs);
            Bus bus = buses.findById(cs.busId).orElse(null);
            String name = bus == null ? cs.busId : bus.busNumber;
            activity.log(cs.busId, "CAMERA_DISCONNECTED", "No camera heartbeat for " + age + " s: the browser tab may be closed, frozen or offline - passengers are NOT being counted", null, null);
            alerts.raise(cs.busId, "camera_lost", "critical", "Camera lost on bus " + name + " (no signal for " + age + " s)");
            if (bus != null) views.broadcast(bus);
            n++;
        }
        return n;
    }
}
