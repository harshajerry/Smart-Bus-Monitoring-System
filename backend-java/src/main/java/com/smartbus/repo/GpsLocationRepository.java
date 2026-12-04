package com.smartbus.repo;

import com.smartbus.domain.GpsLocation;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GpsLocationRepository extends JpaRepository<GpsLocation, Long> {
    List<GpsLocation> findByBusIdAndRecordedAtBetweenOrderByRecordedAtDesc(String busId, Instant from, Instant to, Pageable page);

    long deleteByBusId(String busId);

    long deleteByRecordedAtBefore(Instant cutoff);
}
