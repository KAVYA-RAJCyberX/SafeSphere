package com.safesphere.incidents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DetectionEventRepository extends JpaRepository<DetectionEvent, UUID> {

    Optional<DetectionEvent> findFirstByTenantIdAndCameraIdAndTypeAndZoneNameAndEventTimestampGreaterThanEqualOrderByEventTimestampDesc(
            UUID tenantId,
            UUID cameraId,
            String type,
            String zoneName,
            Instant since
    );

    Optional<DetectionEvent> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<DetectionEvent> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
