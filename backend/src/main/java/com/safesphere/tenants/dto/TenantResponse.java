package com.safesphere.tenants.dto;

import java.time.Instant;
import java.util.UUID;

public record TenantResponse(
        UUID id,
        String name,
        String slug,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
}
