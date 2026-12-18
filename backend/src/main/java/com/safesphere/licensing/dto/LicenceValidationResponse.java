package com.safesphere.licensing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record LicenceValidationResponse(
        boolean valid,
        UUID licenceId,
        String status,
        int maxCameras,
        List<String> enabledModules,
        boolean inGracePeriod,
        LocalDate gracePeriodEndsOn,
        String message
) {
}
