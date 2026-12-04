package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One row per bus: identity, route, live passenger count and the latest GPS fix. */
@Entity
@Table(name = "buses")
public class Bus {
    @Id @Column(name = "bus_id", length = 40) public String busId;
    @Column(name = "bus_number", nullable = false, unique = true, length = 60) public String busNumber;
    @Column(name = "route_id", length = 40) public String routeId;
    public int capacity = 50;
    public int passengers;
    public int entered;
    public int exited;
    /** SHA-256 of the key a GPS device / phone uses. The key itself is never stored. */
    @Column(name = "device_key_hash", unique = true, length = 64) public String deviceKeyHash;

    @Column(name = "last_lat") public Double lastLat;
    @Column(name = "last_lon") public Double lastLon;
    @Column(name = "last_accuracy_m") public Double lastAccuracyM;
    @Column(name = "last_speed_kmh") public Double lastSpeedKmh;
    @Column(name = "last_gps_at") public Instant lastGpsAt;
    @Column(name = "last_gps_source", length = 12) public String lastGpsSource;
    @Column(name = "last_gps_simulated") public boolean lastGpsSimulated;
    @Column(name = "gps_stored_at") public Instant gpsStoredAt;
    @Column(name = "gps_logged_at") public Instant gpsLoggedAt;

    @Column(name = "last_count_at") public Instant lastCountAt;
    @Column(name = "last_seen_at") public Instant lastSeenAt;
    @Column(name = "created_at") public Instant createdAt;
    @Column(name = "updated_at") public Instant updatedAt;
}
