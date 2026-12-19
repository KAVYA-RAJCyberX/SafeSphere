package com.safesphere.incidents;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Incident> findFirstByEventIdAndTenantId(UUID eventId, UUID tenantId);

    List<Incident> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    @Query("""
            SELECT i FROM Incident i
            JOIN DetectionEvent de ON de.id = i.eventId AND de.tenantId = i.tenantId
            JOIN Camera c ON c.id = de.cameraId AND c.tenantId = i.tenantId
            WHERE i.tenantId = :tenantId AND c.siteId = :siteId
            ORDER BY i.createdAt DESC
            """)
    List<Incident> findAllByTenantIdAndSiteIdOrderByCreatedAtDesc(
            @Param("tenantId") UUID tenantId,
            @Param("siteId") UUID siteId
    );

    List<Incident> findAllByStatusAndEscalatedAtIsNullAndCreatedAtBefore(IncidentStatus status, Instant cutoff);
}
