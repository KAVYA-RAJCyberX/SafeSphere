package com.safesphere.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Records security and tenant audit events in their own transaction so failed
 * attempts and permission denials persist even when the main request fails.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID tenantId, UUID userId, String action, String entity, UUID entityId, String ip) {
        saveEntry(tenantId, userId, action, entity, entityId, ip);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void recordInCurrentTransaction(UUID tenantId, UUID userId, String action, String entity, UUID entityId, String ip) {
        saveEntry(tenantId, userId, action, entity, entityId, ip);
    }

    private void saveEntry(UUID tenantId, UUID userId, String action, String entity, UUID entityId, String ip) {
        if (tenantId == null) {
            log.warn("Skipping DB audit log with null tenantId: action={} entity={} ip={}", action, entity, ip);
            return;
        }
        AuditLog entry = new AuditLog();
        entry.setTenantId(tenantId);
        entry.setUserId(userId);
        entry.setAction(action);
        entry.setEntity(entity);
        entry.setEntityId(entityId);
        entry.setIp(ip);
        entry.setEventTimestamp(Instant.now());
        auditLogRepository.save(entry);
    }
}
