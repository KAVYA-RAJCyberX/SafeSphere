package com.safesphere.analytics.dto;

import java.time.Instant;

public record TimeSeriesPoint(
        Instant periodStart,
        long count
) {
}
