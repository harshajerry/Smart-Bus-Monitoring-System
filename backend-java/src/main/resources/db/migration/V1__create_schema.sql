-- Smart Bus Monitoring - database schema (MySQL 8 / InnoDB). Applied automatically by Flyway at start-up.

CREATE TABLE app_users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(60)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(12)  NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'VIEWER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE routes (
    route_id   VARCHAR(40)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    created_at DATETIME(6)  NULL,
    updated_at DATETIME(6)  NULL,
    PRIMARY KEY (route_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE route_stops (
    route_id   VARCHAR(40) NOT NULL,
    stop_order INT         NOT NULL,
    stop_name  VARCHAR(80) NULL,
    lat        DOUBLE      NOT NULL,
    lon        DOUBLE      NOT NULL,
    PRIMARY KEY (route_id, stop_order),
    CONSTRAINT fk_route_stops_route FOREIGN KEY (route_id) REFERENCES routes (route_id) ON DELETE CASCADE,
    CONSTRAINT chk_stop_lat CHECK (lat BETWEEN -90 AND 90),
    CONSTRAINT chk_stop_lon CHECK (lon BETWEEN -180 AND 180)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE buses (
    bus_id             VARCHAR(40) NOT NULL,
    bus_number         VARCHAR(60) NOT NULL,
    route_id           VARCHAR(40) NULL,
    capacity           INT         NOT NULL DEFAULT 50,
    passengers         INT         NOT NULL DEFAULT 0,
    entered            INT         NOT NULL DEFAULT 0,
    exited             INT         NOT NULL DEFAULT 0,
    device_key_hash    VARCHAR(64) NULL,
    last_lat           DOUBLE      NULL,
    last_lon           DOUBLE      NULL,
    last_accuracy_m    DOUBLE      NULL,
    last_speed_kmh     DOUBLE      NULL,
    last_gps_at        DATETIME(6) NULL,
    last_gps_source    VARCHAR(12) NULL,
    last_gps_simulated BOOLEAN     NOT NULL DEFAULT FALSE,
    gps_stored_at      DATETIME(6) NULL,
    gps_logged_at      DATETIME(6) NULL,
    last_count_at      DATETIME(6) NULL,
    last_seen_at       DATETIME(6) NULL,
    created_at         DATETIME(6) NULL,
    updated_at         DATETIME(6) NULL,
    PRIMARY KEY (bus_id),
    CONSTRAINT uq_buses_number UNIQUE (bus_number),
    CONSTRAINT uq_buses_device_key UNIQUE (device_key_hash),
    CONSTRAINT fk_buses_route FOREIGN KEY (route_id) REFERENCES routes (route_id),
    CONSTRAINT chk_buses_capacity CHECK (capacity BETWEEN 1 AND 500),
    CONSTRAINT chk_buses_passengers CHECK (passengers >= 0 AND passengers <= capacity),
    CONSTRAINT chk_buses_totals CHECK (entered >= 0 AND exited >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_buses_route ON buses (route_id);

CREATE TABLE journeys (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    bus_id           VARCHAR(40) NOT NULL,
    route_id         VARCHAR(40) NULL,
    started_at       DATETIME(6) NOT NULL,
    ended_at         DATETIME(6) NULL,
    start_passengers INT         NOT NULL DEFAULT 0,
    end_passengers   INT         NULL,
    entries          INT         NOT NULL DEFAULT 0,
    exits            INT         NOT NULL DEFAULT 0,
    peak_passengers  INT         NOT NULL DEFAULT 0,
    started_by       VARCHAR(60) NULL,
    ended_by         VARCHAR(60) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_journeys_bus FOREIGN KEY (bus_id) REFERENCES buses (bus_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_journeys_bus_start ON journeys (bus_id, started_at);

CREATE TABLE passenger_events (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    bus_id        VARCHAR(40) NOT NULL,
    event_uuid    VARCHAR(64) NOT NULL,
    event_type    VARCHAR(10) NOT NULL,
    applied       BOOLEAN     NOT NULL,
    reject_reason VARCHAR(30) NULL,
    track_id      INT         NULL,
    confidence    DOUBLE      NULL,
    count_after   INT         NOT NULL,
    occurred_at   DATETIME(6) NULL,
    created_at    DATETIME(6) NULL,
    journey_id    BIGINT      NULL,
    source        VARCHAR(12) NULL,
    actor         VARCHAR(60) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_events_bus_uuid UNIQUE (bus_id, event_uuid),
    CONSTRAINT fk_events_bus FOREIGN KEY (bus_id) REFERENCES buses (bus_id) ON DELETE CASCADE,
    CONSTRAINT chk_events_type CHECK (event_type IN ('ENTRY', 'EXIT', 'ADJUST')),
    CONSTRAINT chk_events_count CHECK (count_after >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_events_bus_time ON passenger_events (bus_id, occurred_at);

CREATE TABLE gps_locations (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    bus_id      VARCHAR(40) NOT NULL,
    lat         DOUBLE      NOT NULL,
    lon         DOUBLE      NOT NULL,
    accuracy_m  DOUBLE      NULL,
    speed_kmh   DOUBLE      NULL,
    source      VARCHAR(12) NOT NULL,
    simulated   BOOLEAN     NOT NULL DEFAULT FALSE,
    recorded_at DATETIME(6) NOT NULL,
    received_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_gps_bus FOREIGN KEY (bus_id) REFERENCES buses (bus_id) ON DELETE CASCADE,
    CONSTRAINT chk_gps_lat CHECK (lat BETWEEN -90 AND 90),
    CONSTRAINT chk_gps_lon CHECK (lon BETWEEN -180 AND 180)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_gps_bus_time ON gps_locations (bus_id, recorded_at);

CREATE TABLE camera_status (
    bus_id          VARCHAR(40)  NOT NULL,
    state           VARCHAR(14)  NOT NULL,
    detection_state VARCHAR(20)  NULL,
    fps             DOUBLE       NULL,
    avg_confidence  DOUBLE       NULL,
    people_visible  INT          NULL,
    error_message   VARCHAR(300) NULL,
    last_heartbeat  DATETIME(6)  NULL,
    updated_at      DATETIME(6)  NULL,
    PRIMARY KEY (bus_id),
    CONSTRAINT fk_camera_bus FOREIGN KEY (bus_id) REFERENCES buses (bus_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Logs and alerts have no foreign key on purpose: they are kept as history even after a bus is deleted.
CREATE TABLE activity_logs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    bus_id      VARCHAR(40)  NULL,
    kind        VARCHAR(30)  NOT NULL,
    message     VARCHAR(300) NOT NULL,
    count_after INT          NULL,
    actor       VARCHAR(60)  NULL,
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_activity_time ON activity_logs (created_at);
CREATE INDEX idx_activity_bus_time ON activity_logs (bus_id, created_at);
CREATE INDEX idx_activity_kind_time ON activity_logs (kind, created_at);

CREATE TABLE alerts (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    bus_id      VARCHAR(40)  NULL,
    kind        VARCHAR(30)  NOT NULL,
    severity    VARCHAR(12)  NOT NULL,
    message     VARCHAR(300) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    resolved_at DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_alert_severity CHECK (severity IN ('info', 'warning', 'critical'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_alerts_bus_kind ON alerts (bus_id, kind, resolved_at);
CREATE INDEX idx_alerts_created ON alerts (created_at);
