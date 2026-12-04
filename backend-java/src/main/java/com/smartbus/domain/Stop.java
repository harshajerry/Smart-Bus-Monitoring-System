package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class Stop {
    @Column(name = "stop_name", length = 80) public String name;
    public double lat;
    public double lon;

    public Stop() { }

    public Stop(String name, double lat, double lon) {
        this.name = name;
        this.lat = lat;
        this.lon = lon;
    }
}
