package com.example.floodtelemetry.dto;

import com.example.floodtelemetry.model.Severity;

import java.time.LocalDateTime;
import java.util.UUID;

public record AlertResponse(
        UUID id,
        String zoneId,
        Severity severity,
        Double waterLevelCm,
        Double latitude,
        Double longitude,
        Double packetLossRate,
        String protocol,
        LocalDateTime createdAt
) {
}
