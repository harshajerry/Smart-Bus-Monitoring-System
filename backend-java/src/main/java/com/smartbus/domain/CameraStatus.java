package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Latest camera / tracking status reported by the browser for a bus. */
@Entity
@Table(name = "camera_status")
public class CameraStatus {
    @Id @Column(name = "bus_id", length = 40) public String busId;
    /** STARTING, RUNNING, STOPPED, ERROR, DISCONNECTED, LOST (no heartbeat) */
    @Column(nullable = false, length = 14) public String state;
    @Column(name = "detection_state", length = 20) public String detectionState;
    public Double fps;
    @Column(name = "avg_confidence") public Double avgConfidence;
    @Column(name = "people_visible") public Integer peopleVisible;
    @Column(name = "error_message", length = 300) public String errorMessage;
    @Column(name = "last_heartbeat") public Instant lastHeartbeat;
    @Column(name = "updated_at") public Instant updatedAt;
}
