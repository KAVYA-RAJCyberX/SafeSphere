package com.safesphere.analytics.dto;

public record BreakdownCount(
        String key,
        String label,
        long count
) {
}
