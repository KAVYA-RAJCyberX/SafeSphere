package com.safesphere.incidents.dto;

import com.safesphere.incidents.IncidentStatus;

import java.util.UUID;

public record EdgeEventResponse(
        UUID eventId,
        UUID incidentId,
        boolean duplicate,
        IncidentStatus incidentStatus,
        String message
) {
}
