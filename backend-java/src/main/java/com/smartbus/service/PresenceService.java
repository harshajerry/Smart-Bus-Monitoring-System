package com.smartbus.service;

import com.smartbus.config.AppProps;
import com.smartbus.domain.Bus;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

/** Marks a bus as "seen" whenever it sends anything, and records when it comes back after being offline. */
@Component
public class PresenceService {
    private final AppProps props;
    private final AlertService alerts;
    private final ActivityService activity;

    public PresenceService(AppProps props, AlertService alerts, ActivityService activity) {
        this.props = props;
        this.alerts = alerts;
        this.activity = activity;
    }

    public void seen(Bus bus, Instant now) {
        boolean wasOffline = bus.lastSeenAt == null || Duration.between(bus.lastSeenAt, now).getSeconds() > props.offlineAfterSeconds();
        bus.lastSeenAt = now;
        if (wasOffline) {
            boolean recovered = alerts.resolve(bus.busId, "bus_offline", "Bus " + bus.busNumber + " is sending data again");
            if (!recovered) activity.log(bus.busId, "BUS_ONLINE", "Bus " + bus.busNumber + " is online", null, null);
        }
    }
}
