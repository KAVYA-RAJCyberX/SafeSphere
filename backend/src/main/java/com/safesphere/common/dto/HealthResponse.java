package com.safesphere.common.dto;

import java.time.Instant;

/**
 * DTO returned by the backend health endpoint.
 */
public record HealthResponse(
        String status,
        String service,
        Instant timestamp
) {
}
