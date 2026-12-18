package com.safesphere.incidents.dto;

import com.safesphere.incidents.IncidentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record UpdateIncidentStatusRequest(
        @NotNull IncidentStatus status,
        UUID assignedTo,
        @Size(max = 2000) String notes,
        @Size(max = 1000) String falsePositiveReason
) {
}
