package com.example.floodtelemetry.repository;

import com.example.floodtelemetry.model.FloodAlert;
import com.example.floodtelemetry.model.Severity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FloodAlertRepository extends JpaRepository<FloodAlert, UUID> {

    List<FloodAlert> findByZoneIdOrderByCreatedAtDesc(String zoneId);

    List<FloodAlert> findBySeverityInAndCreatedAtAfterOrderByCreatedAtDesc(
            Collection<Severity> severities,
            LocalDateTime createdAt
    );
}
