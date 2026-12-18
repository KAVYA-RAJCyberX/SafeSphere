package com.safesphere.incidents.dto;

import com.safesphere.incidents.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

public record IncidentResponse(
        UUID id,
        UUID tenantId,
        UUID eventId,
        IncidentStatus status,
        UUID assignedTo,
        String notes,
        String falsePositiveReason,
        Instant acknowledgedAt,
        Instant resolvedAt,
        Instant escalatedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
