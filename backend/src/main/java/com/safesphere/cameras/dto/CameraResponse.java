package com.safesphere.cameras.dto;

import java.util.UUID;

public record CameraResponse(
        UUID id,
        UUID tenantId,
        UUID siteId,
        String name,
        String zoneName,
        String status
) {
}
