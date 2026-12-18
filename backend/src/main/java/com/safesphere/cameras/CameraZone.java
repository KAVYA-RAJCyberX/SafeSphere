package com.safesphere.cameras;

import com.safesphere.common.tenant.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "camera_zones")
@Getter
@Setter
@NoArgsConstructor
public class CameraZone extends TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "camera_id", nullable = false)
    private UUID cameraId;

    @Column(nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "polygon_points", columnDefinition = "jsonb", nullable = false)
    private List<PolygonPoint> polygonPoints;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 100)
    private CameraZoneRuleType ruleType;
}
