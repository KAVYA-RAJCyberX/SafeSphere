package com.safesphere.subscriptions.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PlanResponse(
        UUID id,
        String code,
        String name,
        String billingTerm,
        int maxCameras,
        int maxSites,
        int maxUsers,
        List<String> enabledModules,
        int evidenceStorageGb,
        int retentionDays,
        String supportLevel,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
