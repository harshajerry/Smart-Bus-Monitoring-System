package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.CameraView;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GpsAndCameraServiceTest {
    private World w;

    @BeforeEach
    void setUp() {
        w = new World();
        w.addBus("BUS001", "KA-01-F-1001", null, 50);
        w.addBus("BUS002", "KA-01-F-1002", null, 50);
    }

    private BusView fix(String bus, double lat, double lon, Double accuracy, Double kmh, Double mps, Boolean simulated, String time) {
        return w.gps.record(bus, new Dto.GpsIn(lat, lon, accuracy, kmh, mps, time, simulated), "BROWSER", "admin");
    }

    private CameraView cam(String state, String error) {
        return w.camera.report("BUS001", new Dto.CameraStatusIn(state, "tracking", 12.0, 0.8, 2, error), "admin");
    }

    private long open(String bus, String kind) {
        return w.alerts.list(bus, true, 50).stream().filter(a -> a.kind().equals(kind)).count();
    }

    // ------------------------------------------------------------------ GPS
    @Test
    void latestLocationIsStoredWithAccuracySpeedAndTime() {
        BusView v = fix("BUS001", 12.9, 77.6, 8.0, 30.0, null, false, null);
        assertEquals(12.9, v.location().lat(), 0.00001);
        assertEquals(8.0, v.location().accuracy(), 0.001);
        assertEquals(30.0, v.location().speedKmh(), 0.001);
        assertEquals("BROWSER", v.location().source());
        assertFalse(v.location().simulated());
        assertEquals("live", v.location().state());
        assertEquals(w.clock.instant(), v.lastGpsAt());
    }

    @Test
    void speedInMetresPerSecondIsConvertedToKmh() {
        assertEquals(36.0, fix("BUS001", 12.9, 77.6, 5.0, null, 10.0, false, null).location().speedKmh(), 0.001);
    }

    @Test
    void routeHistoryIsSampledAndChronological() {
        fix("BUS001", 12.900, 77.600, 5.0, null, null, false, null);
        w.clock.advance(2);
        fix("BUS001", 12.901, 77.600, 5.0, null, null, false, null);   // within 5 s of the stored point: not stored again
        w.clock.advance(4);
        fix("BUS001", 12.902, 77.600, 5.0, null, null, false, null);   // 6 s after the first stored point: stored
        w.clock.advance(6);
        fix("BUS001", 12.903, 77.600, 5.0, null, null, false, null);
        var history = w.gps.history("BUS001", null, null, 100);
        assertEquals(3, history.size());
        assertEquals(12.900, history.get(0).lat(), 0.00001);
        assertEquals(12.903, history.get(2).lat(), 0.00001);
        assertEquals(12.903, w.buses.get("BUS001").location().lat(), 0.00001);
    }

    @Test
    void simulatedCoordinatesAreAlwaysLabelledAsSimulated() {
        BusView v = fix("BUS001", 12.9, 77.6, 5.0, null, null, true, null);
        assertTrue(v.location().simulated());
        assertEquals("SIMULATED", v.location().source());
        assertTrue(w.live.publicViews.get(w.live.publicViews.size() - 1).location().simulated());
        assertTrue(w.gps.history("BUS001", null, null, 10).get(0).simulated());
        assertTrue(w.activityOf("BUS001", "GPS_UPDATE").get(0).message().contains("SIMULATED"));
        BusView real = fix("BUS002", 12.9, 77.6, 5.0, null, null, false, null);
        assertFalse(real.location().simulated());
    }

    @Test
    void invalidLocationsAreRejected() {
        Check.status(422, () -> fix("BUS001", 91, 77.6, 5.0, null, null, false, null));
        Check.status(422, () -> fix("BUS001", 12.9, 181, 5.0, null, null, false, null));
        Check.status(422, () -> fix("BUS001", 12.9, 77.6, -3.0, null, null, false, null));
        Check.status(422, () -> w.gps.record("BUS001", new Dto.GpsIn(null, 77.6, null, null, null, null, false), "BROWSER", "admin"));
        Check.status(422, () -> fix("BUS001", 12.9, 77.6, 5.0, null, null, false, "2020-01-01T00:00:00Z"));
        Check.status(404, () -> fix("NOPE", 12.9, 77.6, 5.0, null, null, false, null));
        assertNull(w.buses.get("BUS001").location());
    }

    @Test
    void weakSignalRaisesAnAlertAndRecovers() {
        BusView weak = fix("BUS001", 12.9, 77.6, 250.0, null, null, false, null);
        assertEquals("weak", weak.location().state());
        assertEquals(1, open("BUS001", "gps_weak"));
        fix("BUS001", 12.9, 77.6, 250.0, null, null, false, null);
        assertEquals(1, open("BUS001", "gps_weak"));
        w.clock.advance(1);
        fix("BUS001", 12.9, 77.6, 10.0, null, null, false, null);
        assertEquals(0, open("BUS001", "gps_weak"));
        assertEquals(1, w.activityOf("BUS001", "ALERT_RESOLVED").size());
    }

    @Test
    void oldLocationBecomesStaleAndALostGpsRaisesAnAlertThatClearsOnTheNextFix() {
        fix("BUS001", 12.9, 77.6, 5.0, null, null, false, null);
        w.clock.advance(31);
        assertEquals("stale", w.buses.get("BUS001").location().state());
        cam("RUNNING", null);                                    // the bus is still online (camera heartbeat) but has no GPS
        w.clock.advance(35);
        cam("RUNNING", null);
        assertEquals(1, w.gps.checkLost());
        assertEquals(1, open("BUS001", "gps_lost"));
        assertEquals(0, w.gps.checkLost());
        fix("BUS001", 12.91, 77.6, 5.0, null, null, false, null);
        assertEquals(0, open("BUS001", "gps_lost"));
    }

    @Test
    void anOlderFixDoesNotMoveTheBusBackwards() {
        fix("BUS001", 12.95, 77.6, 5.0, null, null, false, w.clock.instant().toString());
        fix("BUS001", 12.90, 77.6, 5.0, null, null, false, w.clock.instant().minusSeconds(120).toString());
        assertEquals(12.95, w.buses.get("BUS001").location().lat(), 0.00001);
        assertEquals(2, w.gps.history("BUS001", null, null, 10).size());
    }

    @Test
    void everyBusKeepsItsOwnLocation() {
        fix("BUS001", 12.90, 77.6, 5.0, null, null, false, null);
        fix("BUS002", 13.05, 77.7, 5.0, null, null, false, null);
        assertEquals(12.90, w.buses.get("BUS001").location().lat(), 0.00001);
        assertEquals(13.05, w.buses.get("BUS002").location().lat(), 0.00001);
        assertEquals(1, w.gps.history("BUS001", null, null, 10).size());
    }

    @Test
    void browserGpsProblemsAreRecordedAsAlertsAndRecoveries() {
        w.clientEvents.record("BUS001", new Dto.ClientEventIn("GPS_ERROR", "Location permission denied"), "admin");
        assertEquals(1, open("BUS001", "gps_error"));
        assertEquals(1, w.activityOf("BUS001", "GPS_ERROR").size());
        w.clientEvents.record("BUS001", new Dto.ClientEventIn("GPS_RECOVERED", null), "admin");
        assertEquals(0, open("BUS001", "gps_error"));
        Check.status(422, () -> w.clientEvents.record("BUS001", new Dto.ClientEventIn("HACK", "x"), "admin"));
    }

    // ------------------------------------------------------------------ camera
    @Test
    void cameraStartIsLoggedAndHealthIsActive() {
        CameraView c = cam("RUNNING", null);
        assertEquals("active", c.health());
        assertEquals(12.0, c.fps(), 0.001);
        assertEquals(2, c.peopleVisible());
        assertEquals(1, w.activityOf("BUS001", "CAMERA_STARTED").size());
        cam("RUNNING", null);
        assertEquals(1, w.activityOf("BUS001", "CAMERA_STARTED").size());
    }

    @Test
    void aCameraThatStopsSendingHeartbeatsIsReportedLostAndRecovers() {
        cam("RUNNING", null);
        w.clock.advance(10);
        assertEquals(0, w.camera.checkLost());
        w.clock.advance(10);
        assertEquals(1, w.camera.checkLost());
        assertEquals("lost", w.buses.get("BUS001").camera().health());
        assertEquals(1, open("BUS001", "camera_lost"));
        assertEquals(1, w.activityOf("BUS001", "CAMERA_DISCONNECTED").size());
        assertEquals(0, w.camera.checkLost());
        cam("RUNNING", null);
        assertEquals(0, open("BUS001", "camera_lost"));
        assertEquals(1, w.activityOf("BUS001", "CAMERA_RECONNECTED").size());
        assertEquals("active", w.buses.get("BUS001").camera().health());
    }

    @Test
    void stoppingTheCameraIsLoggedAndNotAnError() {
        cam("RUNNING", null);
        CameraView c = cam("STOPPED", null);
        assertEquals("stopped", c.health());
        assertEquals(1, w.activityOf("BUS001", "CAMERA_STOPPED").size());
        w.clock.advance(60);
        assertEquals(0, w.camera.checkLost());
        assertEquals(0, open("BUS001", "camera_lost"));
    }

    @Test
    void disconnectedCameraRaisesAnAlertWithTheErrorMessage() {
        CameraView c = cam("DISCONNECTED", "Camera unplugged");
        assertEquals("error", c.health());
        assertEquals("Camera unplugged", c.error());
        assertEquals(1, open("BUS001", "camera_lost"));
        assertTrue(w.activityOf("BUS001", "CAMERA_DISCONNECTED").get(0).message().contains("Camera unplugged"));
        Check.status(422, () -> cam("EXPLODED", null));
        Check.status(404, () -> w.camera.report("NOPE", new Dto.CameraStatusIn("RUNNING", null, null, null, null, null), "admin"));
    }

    @Test
    void aBusWithoutAnyCameraReportShowsNever() {
        assertEquals("never", w.buses.get("BUS001").camera().health());
    }

    // ------------------------------------------------------------------ online / offline
    @Test
    void aBusGoesOfflineWhenItSendsNothingAndComesBackOnline() {
        cam("RUNNING", null);
        assertTrue(w.buses.get("BUS001").online());
        w.clock.advance(31);
        assertFalse(w.buses.get("BUS001").online());
        assertEquals(1, w.buses.checkOffline());
        assertEquals(1, open("BUS001", "bus_offline"));
        assertEquals(0, w.buses.checkOffline());
        cam("RUNNING", null);
        assertTrue(w.buses.get("BUS001").online());
        assertEquals(0, open("BUS001", "bus_offline"));
        assertNotNull(w.buses.get("BUS001").lastSeenAt());
    }

    @Test
    void aBusThatNeverSentAnythingIsOfflineWithoutAnAlert() {
        assertFalse(w.buses.get("BUS002").online());
        assertEquals(0, w.buses.checkOffline());
        assertEquals(Instant.parse("2026-10-24T10:00:00Z"), w.clock.instant());
    }
}
