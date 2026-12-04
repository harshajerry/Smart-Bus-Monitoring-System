package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One trip of a bus (started and ended by an operator). */
@Entity
@Table(name = "journeys")
public class Journey {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "bus_id", nullable = false, length = 40) public String busId;
    @Column(name = "route_id", length = 40) public String routeId;
    @Column(name = "started_at", nullable = false) public Instant startedAt;
    @Column(name = "ended_at") public Instant endedAt;
    @Column(name = "start_passengers") public int startPassengers;
    @Column(name = "end_passengers") public Integer endPassengers;
    public int entries;
    public int exits;
    @Column(name = "peak_passengers") public int peakPassengers;
    @Column(name = "started_by", length = 60) public String startedBy;
    @Column(name = "ended_by", length = 60) public String endedBy;
}
