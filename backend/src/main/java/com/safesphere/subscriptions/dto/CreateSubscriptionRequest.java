package com.safesphere.subscriptions.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateSubscriptionRequest(
        @NotNull UUID tenantId,
        UUID planId,
        @NotBlank String installationId,
        @Min(1) Integer maxCameras,
        @Min(1) Integer maxSites,
        @Min(1) Integer maxUsers,
        List<String> enabledModules,
        @NotNull LocalDate startDate,
        @NotNull LocalDate expiryDate,
        @Min(0) Integer gracePeriodDays
) {
}
