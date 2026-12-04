package com.smartbus.repo;

import com.smartbus.domain.RouteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RouteRepository extends JpaRepository<RouteEntity, String> { }
