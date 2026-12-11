package com.example.floodtelemetry.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "flood_alerts", indexes = {
        @Index(name = "idx_flood_alerts_zone_created", columnList = "zone_id, created_at"),
        @Index(name = "idx_flood_alerts_severity_created", columnList = "severity, created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class FloodAlert {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "zone_id", nullable = false, length = 120)
    private String zoneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Column(name = "water_level_cm", nullable = false)
    private Double waterLevelCm;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "packet_loss_rate", nullable = false)
    private Double packetLossRate;

    @Column(nullable = false, length = 10)
    private String protocol;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void setCreatedAtIfMissing() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
