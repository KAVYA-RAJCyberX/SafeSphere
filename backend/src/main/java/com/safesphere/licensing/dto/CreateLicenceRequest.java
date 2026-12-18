package com.safesphere.licensing.dto;

import com.safesphere.licensing.LicenceModule;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

public record CreateLicenceRequest(
        @NotNull UUID tenantId,
        @NotNull UUID siteId,
        @Min(1) int maxCameras,
        @NotEmpty Set<LicenceModule> modules,
        @NotNull LocalDate startDate,
        @NotNull LocalDate expiryDate
) {
}
