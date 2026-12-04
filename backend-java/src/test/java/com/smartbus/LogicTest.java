package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartbus.logic.DeviceKeys;
import com.smartbus.logic.GpsPolicy;
import com.smartbus.logic.OccupancyPolicy;
import com.smartbus.logic.TimeUtil;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LogicTest {
    private final OccupancyPolicy policy = new OccupancyPolicy(24, 50, 74);

    @Test
    void occupancyCategoriesForCapacity50MatchTheSpecification() {
        int[] counts = {0, 12, 13, 25, 26, 37, 38, 50};
        String[] expected = {"free", "free", "less", "less", "medium", "medium", "full", "full"};
        for (int i = 0; i < counts.length; i++) {
            assertEquals(expected[i], policy.status(counts[i], 50), counts[i] + " passengers");
        }
    }

    @Test
    void upperBoundsAreTheNumbersShownToUsers() {
        int[] ub = policy.upperBounds(50);
        assertEquals(12, ub[0]);
        assertEquals(25, ub[1]);
        assertEquals(37, ub[2]);
    }

    @Test
    void categoriesScaleWithTheCapacity() {
        assertEquals("full", policy.status(30, 40));
        assertEquals("medium", policy.status(29, 40));
        assertEquals("unknown", policy.status(1, 0));
    }

    @Test
    void labelsAndPercent() {
        assertEquals("Less Crowded", OccupancyPolicy.label("less"));
        assertEquals(64.0, OccupancyPolicy.percent(32, 50), 0.001);
        assertEquals(0.0, OccupancyPolicy.percent(5, 0), 0.001);
    }

    @Test
    void invalidThresholdsAreRejected() {
        boolean thrown = false;
        try { new OccupancyPolicy(50, 40, 74); } catch (IllegalArgumentException e) { thrown = true; }
        assertTrue(thrown);
    }

    @Test
    void gpsStateIsLiveWeakStaleOrNone() {
        Instant now = Instant.parse("2026-10-24T10:00:00Z");
        assertEquals("none", GpsPolicy.state(null, null, now, 30, 100));
        assertEquals("live", GpsPolicy.state(now.minusSeconds(5), 12.0, now, 30, 100));
        assertEquals("weak", GpsPolicy.state(now.minusSeconds(5), 250.0, now, 30, 100));
        assertEquals("stale", GpsPolicy.state(now.minusSeconds(31), 12.0, now, 30, 100));
    }

    @Test
    void speedConversionAndDistance() {
        assertEquals(36.0, GpsPolicy.toKmh(null, 10.0), 0.001);
        assertEquals(50.0, GpsPolicy.toKmh(50.0, 99.0), 0.001);
        assertNull(GpsPolicy.toKmh(null, null));
        assertEquals(1112.0, GpsPolicy.haversineM(12.90, 77.6, 12.91, 77.6), 5.0);
    }

    @Test
    void deviceKeysAreHashedNotStored() {
        String key = DeviceKeys.generate();
        assertTrue(key.startsWith("sbk_"));
        assertNotEquals(key, DeviceKeys.hash(key));
        assertEquals(64, DeviceKeys.hash(key).length());
        assertEquals(DeviceKeys.hash(key), DeviceKeys.hash(key));
        assertNotEquals(key, DeviceKeys.generate());
    }

    @Test
    void timeParsingAcceptsIsoUnixAndBlank() {
        assertEquals(Instant.parse("2026-10-24T10:00:00Z"), TimeUtil.parse("2026-10-24T10:00:00Z"));
        assertEquals(Instant.parse("2026-10-24T10:00:00Z"), TimeUtil.parse("2026-10-24T10:00:00+00:00"));
        assertEquals(Instant.parse("2026-10-24T10:00:00Z"), TimeUtil.parse("2026-10-24T10:00:00"));
        assertEquals(Instant.ofEpochSecond(1761300000L), TimeUtil.parse("1761300000"));
        assertEquals(Instant.ofEpochMilli(1761300000123L), TimeUtil.parse("1761300000123"));
        assertNull(TimeUtil.parse("  "));
        Check.status(422, () -> TimeUtil.parse("yesterday"));
        assertFalse(TimeUtil.parse("2026-10-24T10:00:00Z") == null);
    }
}
