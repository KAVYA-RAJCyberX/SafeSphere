package com.safesphere.analytics.dto;

import java.time.Instant;
import java.util.UUID;

public record IncidentReportRow(
        UUID incidentId,
        String status,
        String type,
        String siteName,
        String cameraName,
        String zoneName,
        double confidence,
        Instant eventTimestamp,
        Instant acknowledgedAt,
        String falsePositiveReason
) {
}
