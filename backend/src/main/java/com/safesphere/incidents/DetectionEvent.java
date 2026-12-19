package com.safesphere.incidents;

import com.safesphere.common.tenant.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "detection_events")
@Getter
@Setter
@NoArgsConstructor
public class DetectionEvent extends TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "camera_id", nullable = false)
    private UUID cameraId;

    @Column(nullable = false, length = 100)
    private String type;

    @Column(name = "zone_name", nullable = false)
    private String zoneName = "default";

    @Column(nullable = false)
    private double confidence;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "bbox", columnDefinition = "jsonb", nullable = false)
    private Map<String, Double> bbox = Map.of();

    @Column(name = "evidence_path", length = 1024)
    private String evidencePath;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;
}
