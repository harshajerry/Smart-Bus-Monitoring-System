package com.smartbus.service;

import com.smartbus.domain.Alert;
import com.smartbus.dto.Views.AlertView;
import com.smartbus.live.LiveBroadcaster;
import com.smartbus.repo.AlertRepository;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Alerts open when a problem starts and close (with a recovery entry in the activity log) when it is fixed. */
@Service
public class AlertService {
    private final AlertRepository repo;
    private final ActivityService activity;
    private final LiveBroadcaster live;
    private final Clock clock;

    public AlertService(AlertRepository repo, ActivityService activity, LiveBroadcaster live, Clock clock) {
        this.repo = repo;
        this.activity = activity;
        this.live = live;
        this.clock = clock;
    }

    /** Opens an alert unless one of this kind is already open for the bus. Returns true when a new alert was created. */
    public boolean raise(String busId, String kind, String severity, String message) {
        if (repo.findFirstByBusIdAndKindAndResolvedAtIsNull(busId, kind).isPresent()) return false;
        Alert a = new Alert();
        a.busId = busId;
        a.kind = kind;
        a.severity = severity;
        a.message = message;
        a.createdAt = clock.instant();
        repo.save(a);
        activity.log(busId, "ALERT", message, null, null);
        live.alert(toView(a));
        return true;
    }

    /** Closes the open alert of this kind (if any) and records the recovery. */
    public boolean resolve(String busId, String kind, String recoveryMessage) {
        Optional<Alert> open = repo.findFirstByBusIdAndKindAndResolvedAtIsNull(busId, kind);
        if (open.isEmpty()) return false;
        Alert a = open.get();
        a.resolvedAt = clock.instant();
        repo.save(a);
        activity.log(busId, "ALERT_RESOLVED", recoveryMessage, null, null);
        live.alert(toView(a));
        return true;
    }

    @Transactional(readOnly = true)
    public List<AlertView> list(String busId, boolean openOnly, int limit) {
        Pageable page = PageRequest.of(0, Math.max(1, Math.min(limit, 500)));
        List<Alert> rows;
        if (busId != null && !busId.isBlank()) rows = repo.findByBusIdOrderByCreatedAtDesc(busId, page);
        else if (openOnly) rows = repo.findByResolvedAtIsNullOrderByCreatedAtDesc(page);
        else rows = repo.findAllByOrderByCreatedAtDesc(page);
        return rows.stream().filter(a -> !openOnly || a.resolvedAt == null).map(AlertService::toView).toList();
    }

    static AlertView toView(Alert a) {
        return new AlertView(a.id, a.busId, a.kind, a.severity, a.message, a.createdAt, a.resolvedAt, a.resolvedAt == null);
    }
}
