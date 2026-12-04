package com.smartbus.repo;

import com.smartbus.domain.Alert;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    Optional<Alert> findFirstByBusIdAndKindAndResolvedAtIsNull(String busId, String kind);

    List<Alert> findAllByOrderByCreatedAtDesc(Pageable page);

    List<Alert> findByBusIdOrderByCreatedAtDesc(String busId, Pageable page);

    List<Alert> findByResolvedAtIsNullOrderByCreatedAtDesc(Pageable page);
}
