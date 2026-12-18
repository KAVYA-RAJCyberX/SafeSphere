package com.safesphere.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    List<AuditLog> findAllByTenantIdOrderByEventTimestampDesc(UUID tenantId);

    List<AuditLog> findAllByTenantIdAndAction(UUID tenantId, String action);
}
