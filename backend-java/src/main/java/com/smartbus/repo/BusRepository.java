package com.smartbus.repo;

import com.smartbus.domain.Bus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusRepository extends JpaRepository<Bus, String> {
    boolean existsByRouteId(String routeId);

    boolean existsByBusNumber(String busNumber);

    Optional<Bus> findByDeviceKeyHash(String deviceKeyHash);

    List<Bus> findByRouteId(String routeId);
}
