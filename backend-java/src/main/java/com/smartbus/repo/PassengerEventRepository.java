package com.smartbus.repo;

import com.smartbus.domain.PassengerEvent;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassengerEventRepository extends JpaRepository<PassengerEvent, Long> {
    boolean existsByBusIdAndEventUuid(String busId, String eventUuid);

    List<PassengerEvent> findByBusIdAndOccurredAtBetweenOrderByOccurredAtDesc(String busId, Instant from, Instant to, Pageable page);

    long deleteByBusId(String busId);

    long deleteByOccurredAtBefore(Instant cutoff);
}
