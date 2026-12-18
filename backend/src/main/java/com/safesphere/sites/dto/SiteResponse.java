package com.safesphere.sites.dto;

import java.time.Instant;
import java.util.UUID;

public record SiteResponse(
        UUID id,
        UUID tenantId,
        String name,
        String location,
        String timezone,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
}
