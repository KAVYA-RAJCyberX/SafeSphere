package com.safesphere.licensing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record LicenceResponse(
        UUID id,
        UUID tenantId,
        UUID siteId,
        int maxCameras,
        List<String> modules,
        LocalDate startDate,
        LocalDate expiryDate,
        String status,
        boolean inGracePeriod,
        boolean modulesEnabled,
        Instant expiringSoonFlaggedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
