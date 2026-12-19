package com.safesphere.subscriptions.dto;

import com.safesphere.subscriptions.BillingTerm;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreatePlanRequest(
        @NotBlank String code,
        @NotBlank String name,
        @NotNull BillingTerm billingTerm,
        @Min(1) int maxCameras,
        @Min(1) int maxSites,
        @Min(1) int maxUsers,
        @NotNull List<String> enabledModules,
        @Min(1) int evidenceStorageGb,
        @Min(1) int retentionDays,
        @NotBlank String supportLevel
) {
}
