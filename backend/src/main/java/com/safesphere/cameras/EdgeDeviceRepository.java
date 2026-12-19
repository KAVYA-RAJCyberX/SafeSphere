package com.safesphere.cameras;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EdgeDeviceRepository extends JpaRepository<EdgeDevice, UUID> {
    Optional<EdgeDevice> findByTokenHash(String tokenHash);

    Optional<EdgeDevice> findByIdAndTenantId(UUID id, UUID tenantId);

    List<EdgeDevice> findAllByTenantId(UUID tenantId);
}
