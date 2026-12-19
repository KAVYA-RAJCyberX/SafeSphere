package com.safesphere.subscriptions.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Platform-owner / support overview row. Never contains camera passwords or licence secrets.
 */
public record PlatformTenantOverviewResponse(
        UUID tenantId,
        String tenantName,
        String tenantSlug,
        String tenantStatus,
        UUID subscriptionId,
        String installationId,
        String subscriptionState,
        int maxCameras,
        long registeredCameras,
        long onlineEdgeDevices,
        long totalEdgeDevices,
        Instant lastHeartbeatAt,
        String softwareVersion,
        List<String> enabledModules,
        LocalDate expiryDate,
        int gracePeriodDays
) {
}
