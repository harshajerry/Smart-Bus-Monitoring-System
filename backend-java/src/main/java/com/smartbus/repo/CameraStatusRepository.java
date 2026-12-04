package com.smartbus.repo;

import com.smartbus.domain.CameraStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CameraStatusRepository extends JpaRepository<CameraStatus, String> { }
