package com.example.floodtelemetry.controller;

import com.example.floodtelemetry.dto.ActiveZoneStatusResponse;
import com.example.floodtelemetry.dto.AlertIngestRequest;
import com.example.floodtelemetry.dto.AlertResponse;
import com.example.floodtelemetry.service.TelemetryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/telemetry")
public class TelemetryController {

    private final TelemetryService telemetryService;

    public TelemetryController(TelemetryService telemetryService) {
        this.telemetryService = telemetryService;
    }

    @PostMapping("/alerts")
    public ResponseEntity<AlertResponse> ingestAlert(@Valid @RequestBody AlertIngestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(telemetryService.ingestAlert(request));
    }

    @GetMapping("/zones/active")
    public List<ActiveZoneStatusResponse> getActiveHighRiskZones() {
        return telemetryService.getActiveHighRiskZones();
    }

    @GetMapping("/zones/{zoneId}/history")
    public List<AlertResponse> getAlertsByZone(@PathVariable String zoneId) {
        return telemetryService.getAlertsByZone(zoneId);
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
