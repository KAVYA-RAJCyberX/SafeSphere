package com.safesphere.incidents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Incident> findFirstByEventIdAndTenantId(UUID eventId, UUID tenantId);

    List<Incident> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<Incident> findAllByStatusAndEscalatedAtIsNullAndCreatedAtBefore(IncidentStatus status, Instant cutoff);
}
