package com.safesphere.cameras;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CameraZoneRepository extends JpaRepository<CameraZone, UUID> {
    List<CameraZone> findAllByCameraIdAndTenantIdOrderByCreatedAtAsc(UUID cameraId, UUID tenantId);

    Optional<CameraZone> findByIdAndCameraIdAndTenantId(UUID id, UUID cameraId, UUID tenantId);
}
