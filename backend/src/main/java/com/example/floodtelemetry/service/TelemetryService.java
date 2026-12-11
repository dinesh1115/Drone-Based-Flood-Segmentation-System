package com.example.floodtelemetry.service;

import com.example.floodtelemetry.dto.ActiveZoneStatusResponse;
import com.example.floodtelemetry.dto.AlertIngestRequest;
import com.example.floodtelemetry.dto.AlertResponse;
import com.example.floodtelemetry.model.FloodAlert;
import com.example.floodtelemetry.model.Severity;
import com.example.floodtelemetry.repository.FloodAlertRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TelemetryService {

    private static final String ACTIVE_ZONE_KEY_PREFIX = "active_zones:";
    private static final Duration ACTIVE_ZONE_TTL = Duration.ofMinutes(10);
    private static final Set<Severity> HIGH_RISK_SEVERITIES = EnumSet.of(Severity.HIGH, Severity.CRITICAL);

    private final FloodAlertRepository floodAlertRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public TelemetryService(
            FloodAlertRepository floodAlertRepository,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper
    ) {
        this.floodAlertRepository = floodAlertRepository;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AlertResponse ingestAlert(AlertIngestRequest request) {
        FloodAlert alert = new FloodAlert();
        alert.setZoneId(request.zoneId().trim());
        alert.setSeverity(request.severity());
        alert.setWaterLevelCm(request.waterLevelCm());
        alert.setLatitude(request.latitude());
        alert.setLongitude(request.longitude());
        alert.setPacketLossRate(request.packetLossRate());
        alert.setProtocol(request.protocol().toUpperCase());

        FloodAlert saved = floodAlertRepository.save(alert);
        if (HIGH_RISK_SEVERITIES.contains(saved.getSeverity())) {
            ActiveZoneStatusResponse status = toActiveZoneStatus(saved);
            try {
                redisTemplate.opsForValue().set(
                        ACTIVE_ZONE_KEY_PREFIX + saved.getZoneId(),
                        objectMapper.writeValueAsString(status),
                        ACTIVE_ZONE_TTL
                );
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Could not serialize active zone status", exception);
            }
        }
        return toAlertResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ActiveZoneStatusResponse> getActiveHighRiskZones() {
        List<String> keys = findActiveZoneKeys();
        if (!keys.isEmpty()) {
            List<String> values = redisTemplate.opsForValue().multiGet(keys);
            List<ActiveZoneStatusResponse> cachedStatuses = new ArrayList<>();
            if (values != null) {
                for (String value : values) {
                    if (value != null) {
                        try {
                            cachedStatuses.add(objectMapper.readValue(value, ActiveZoneStatusResponse.class));
                        } catch (JsonProcessingException exception) {
                            throw new IllegalStateException("Could not deserialize cached active zone status", exception);
                        }
                    }
                }
            }
            if (!cachedStatuses.isEmpty()) {
                cachedStatuses.sort(Comparator.comparing(
                        ActiveZoneStatusResponse::updatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ));
                return cachedStatuses;
            }
        }
        return getActiveHighRiskZonesFromDatabase();
    }

    @Transactional(readOnly = true)
    public List<AlertResponse> getAlertsByZone(String zoneId) {
        return floodAlertRepository.findByZoneIdOrderByCreatedAtDesc(zoneId)
                .stream()
                .map(this::toAlertResponse)
                .toList();
    }

    private List<String> findActiveZoneKeys() {
        Set<String> keys = redisTemplate.execute((RedisCallback<Set<String>>) connection -> {
            Set<String> found = new HashSet<>();
            try (Cursor<byte[]> cursor = connection.keyCommands().scan(
                    ScanOptions.scanOptions()
                            .match(ACTIVE_ZONE_KEY_PREFIX + "*")
                            .count(100)
                            .build()
            )) {
                while (cursor.hasNext()) {
                    found.add(new String(cursor.next(), StandardCharsets.UTF_8));
                }
            }
            return found;
        });
        return keys == null ? List.of() : new ArrayList<>(keys);
    }

    private List<ActiveZoneStatusResponse> getActiveHighRiskZonesFromDatabase() {
        LocalDateTime activeSince = LocalDateTime.now().minus(ACTIVE_ZONE_TTL);
        Map<String, ActiveZoneStatusResponse> latestByZone = new LinkedHashMap<>();
        for (FloodAlert alert : floodAlertRepository.findBySeverityInAndCreatedAtAfterOrderByCreatedAtDesc(
                HIGH_RISK_SEVERITIES,
                activeSince
        )) {
            latestByZone.putIfAbsent(alert.getZoneId(), toActiveZoneStatus(alert));
        }
        return new ArrayList<>(latestByZone.values());
    }

    private AlertResponse toAlertResponse(FloodAlert alert) {
        return new AlertResponse(
                alert.getId(),
                alert.getZoneId(),
                alert.getSeverity(),
                alert.getWaterLevelCm(),
                alert.getLatitude(),
                alert.getLongitude(),
                alert.getPacketLossRate(),
                alert.getProtocol(),
                alert.getCreatedAt()
        );
    }

    private ActiveZoneStatusResponse toActiveZoneStatus(FloodAlert alert) {
        return new ActiveZoneStatusResponse(
                alert.getZoneId(),
                alert.getSeverity(),
                alert.getWaterLevelCm(),
                alert.getLatitude(),
                alert.getLongitude(),
                alert.getProtocol(),
                alert.getCreatedAt()
        );
    }
}
