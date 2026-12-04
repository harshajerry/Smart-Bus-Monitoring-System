package com.smartbus.repo;

import com.smartbus.domain.Journey;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JourneyRepository extends JpaRepository<Journey, Long> {
    Optional<Journey> findFirstByBusIdAndEndedAtIsNull(String busId);

    List<Journey> findByBusIdOrderByStartedAtDesc(String busId, Pageable page);

    List<Journey> findAllByOrderByStartedAtDesc(Pageable page);

    long deleteByBusId(String busId);
}
