package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** An alert stays "open" until the problem is fixed (resolved_at is set). */
@Entity
@Table(name = "alerts")
public class Alert {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "bus_id", length = 40) public String busId;
    @Column(nullable = false, length = 30) public String kind;
    @Column(nullable = false, length = 12) public String severity;
    @Column(nullable = false, length = 300) public String message;
    @Column(name = "created_at", nullable = false) public Instant createdAt;
    @Column(name = "resolved_at") public Instant resolvedAt;
}
