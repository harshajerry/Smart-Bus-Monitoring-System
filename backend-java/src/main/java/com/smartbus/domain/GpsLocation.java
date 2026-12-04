package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Route history: stored GPS points. */
@Entity
@Table(name = "gps_locations")
public class GpsLocation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "bus_id", nullable = false, length = 40) public String busId;
    @Column(nullable = false) public double lat;
    @Column(nullable = false) public double lon;
    @Column(name = "accuracy_m") public Double accuracyM;
    @Column(name = "speed_kmh") public Double speedKmh;
    /** BROWSER, DEVICE, SIMULATED */
    @Column(nullable = false, length = 12) public String source;
    public boolean simulated;
    @Column(name = "recorded_at", nullable = false) public Instant recordedAt;
    @Column(name = "received_at") public Instant receivedAt;
}
