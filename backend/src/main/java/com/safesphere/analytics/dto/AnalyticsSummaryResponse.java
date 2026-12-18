package com.safesphere.analytics.dto;

import java.util.List;

public record AnalyticsSummaryResponse(
        long totalIncidents,
        double averageAcknowledgeSeconds,
        double falsePositiveRate,
        List<BreakdownCount> byType,
        List<BreakdownCount> bySite,
        List<BreakdownCount> byCamera,
        List<BreakdownCount> topRepeatingZones
) {
}
