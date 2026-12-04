package com.smartbus.repo;

import com.smartbus.domain.ActivityLog;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findByCreatedAtBetweenOrderByCreatedAtDesc(Instant from, Instant to, Pageable page);

    List<ActivityLog> findByBusIdAndCreatedAtBetweenOrderByCreatedAtDesc(String busId, Instant from, Instant to, Pageable page);

    List<ActivityLog> findByKindAndCreatedAtBetweenOrderByCreatedAtDesc(String kind, Instant from, Instant to, Pageable page);

    List<ActivityLog> findByBusIdAndKindAndCreatedAtBetweenOrderByCreatedAtDesc(String busId, String kind, Instant from, Instant to, Pageable page);

    long deleteByCreatedAtBefore(Instant cutoff);
}
