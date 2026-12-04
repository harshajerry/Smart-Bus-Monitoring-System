package com.smartbus.live;

import com.smartbus.dto.Views.ActivityView;
import com.smartbus.dto.Views.AlertView;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.PublicBus;

/** Pushes changes to connected dashboards / passenger pages (WebSocket in production, a fake in tests). */
public interface LiveBroadcaster {
    void bus(BusView full, PublicBus pub);

    void activity(ActivityView activity);

    void alert(AlertView alert);
}
