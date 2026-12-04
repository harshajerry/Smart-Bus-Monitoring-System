package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "activity_logs")
public class ActivityLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(name = "bus_id", length = 40) public String busId;
    @Column(nullable = false, length = 30) public String kind;
    @Column(nullable = false, length = 300) public String message;
    @Column(name = "count_after") public Integer countAfter;
    @Column(length = 60) public String actor;
    @Column(name = "created_at", nullable = false) public Instant createdAt;
}
