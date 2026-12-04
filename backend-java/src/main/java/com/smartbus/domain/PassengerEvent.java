package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Every counting event (also the ones that were refused because the bus was full / empty). */
@Entity
@Table(name = "passenger_events")
public class PassengerEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "bus_id", nullable = false, length = 40) public String busId;
    /** unique per bus: the same crossing sent twice is stored once */
    @Column(name = "event_uuid", nullable = false, length = 64) public String eventUuid;
    /** ENTRY, EXIT, ADJUST */
    @Column(name = "event_type", nullable = false, length = 10) public String eventType;
    public boolean applied;
    @Column(name = "reject_reason", length = 30) public String rejectReason;
    @Column(name = "track_id") public Integer trackId;
    public Double confidence;
    @Column(name = "count_after") public int countAfter;
    @Column(name = "occurred_at") public Instant occurredAt;
    @Column(name = "created_at") public Instant createdAt;
    @Column(name = "journey_id") public Long journeyId;
    @Column(length = 12) public String source;
    @Column(length = 60) public String actor;
}
