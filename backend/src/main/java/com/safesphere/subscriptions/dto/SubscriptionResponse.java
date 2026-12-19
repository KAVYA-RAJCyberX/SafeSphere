package com.safesphere.subscriptions.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        UUID tenantId,
        UUID planId,
        String installationId,
        String state,
        int maxCameras,
        int maxSites,
        int maxUsers,
        List<String> enabledModules,
        LocalDate startDate,
        LocalDate expiryDate,
        int gracePeriodDays,
        String lastStateReason,
        Instant createdAt,
        Instant updatedAt
) {
}
