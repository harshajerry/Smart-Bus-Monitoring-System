package com.smartbus.config;

import com.smartbus.service.BusService;
import com.smartbus.service.CameraService;
import com.smartbus.service.GpsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background checks: offline buses, lost cameras, lost GPS, old history. */
@Component
public class Schedulers {
    private static final Logger log = LoggerFactory.getLogger(Schedulers.class);
    private final BusService buses;
    private final CameraService cameras;
    private final GpsService gps;

    public Schedulers(BusService buses, CameraService cameras, GpsService gps) {
        this.buses = buses;
        this.cameras = cameras;
        this.gps = gps;
    }

    @Scheduled(fixedDelay = 5_000, initialDelay = 10_000)
    public void monitor() {
        try { cameras.checkLost(); } catch (Exception e) { log.error("camera check failed: {}", e.getMessage()); }
        try { buses.checkOffline(); } catch (Exception e) { log.error("offline check failed: {}", e.getMessage()); }
        try { gps.checkLost(); } catch (Exception e) { log.error("gps check failed: {}", e.getMessage()); }
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void retention() {
        try { buses.purgeOld(); } catch (Exception e) { log.error("retention job failed: {}", e.getMessage()); }
    }
}
