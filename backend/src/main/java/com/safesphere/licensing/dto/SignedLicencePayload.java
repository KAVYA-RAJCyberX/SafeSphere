package com.safesphere.licensing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SignedLicencePayload(
        UUID licenceId,
        UUID tenantId,
        UUID siteId,
        int maxCameras,
        List<String> modules,
        LocalDate startDate,
        LocalDate expiryDate,
        String status,
        Instant issuedAt
) {
}
