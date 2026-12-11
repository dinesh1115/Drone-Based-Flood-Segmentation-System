package com.example.floodtelemetry.dto;

import com.example.floodtelemetry.model.Severity;

import java.time.LocalDateTime;

public record ActiveZoneStatusResponse(
        String zoneId,
        Severity severity,
        Double waterLevelCm,
        Double latitude,
        Double longitude,
        String protocol,
        LocalDateTime updatedAt
) {
}
