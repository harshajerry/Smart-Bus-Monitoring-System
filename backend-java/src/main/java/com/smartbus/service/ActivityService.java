package com.smartbus.service;

import com.smartbus.domain.ActivityLog;
import com.smartbus.dto.Views.ActivityView;
import com.smartbus.live.LiveBroadcaster;
import com.smartbus.repo.ActivityRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The activity log: everything that happens is written here and pushed live. */
@Service
public class ActivityService {
    private static final Instant FAR_PAST = Instant.parse("1971-01-01T00:00:00Z");
    private static final Instant FAR_FUTURE = Instant.parse("2999-12-31T00:00:00Z");

    private final ActivityRepository repo;
    private final LiveBroadcaster live;
    private final Clock clock;

    public ActivityService(ActivityRepository repo, LiveBroadcaster live, Clock clock) {
        this.repo = repo;
        this.live = live;
        this.clock = clock;
    }

    public ActivityView log(String busId, String kind, String message, Integer countAfter, String actor) {
        ActivityLog a = new ActivityLog();
        a.busId = busId;
        a.kind = kind;
        a.message = message.length() > 300 ? message.substring(0, 300) : message;
        a.countAfter = countAfter;
        a.actor = actor;
        a.createdAt = clock.instant();
        repo.save(a);
        ActivityView v = toView(a);
        live.activity(v);
        return v;
    }

    @Transactional(readOnly = true)
    public List<ActivityView> search(String busId, String kind, Instant from, Instant to, int limit) {
        Pageable page = PageRequest.of(0, Math.max(1, Math.min(limit, 1000)));
        Instant f = from != null ? from : FAR_PAST;
        Instant t = to != null ? to : FAR_FUTURE;
        boolean hasBus = busId != null && !busId.isBlank();
        boolean hasKind = kind != null && !kind.isBlank();
        String k = hasKind ? kind.toUpperCase() : null;
        List<ActivityLog> rows;
        if (hasBus && hasKind) rows = repo.findByBusIdAndKindAndCreatedAtBetweenOrderByCreatedAtDesc(busId, k, f, t, page);
        else if (hasBus) rows = repo.findByBusIdAndCreatedAtBetweenOrderByCreatedAtDesc(busId, f, t, page);
        else if (hasKind) rows = repo.findByKindAndCreatedAtBetweenOrderByCreatedAtDesc(k, f, t, page);
        else rows = repo.findByCreatedAtBetweenOrderByCreatedAtDesc(f, t, page);
        return rows.stream().map(ActivityService::toView).toList();
    }

    static ActivityView toView(ActivityLog a) {
        return new ActivityView(a.id, a.busId, a.kind, a.message, a.countAfter, a.actor, a.createdAt);
    }
}
