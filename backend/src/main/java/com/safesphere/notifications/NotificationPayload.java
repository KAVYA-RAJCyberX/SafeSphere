package com.safesphere.notifications;

import java.time.Instant;
import java.util.UUID;

public record NotificationPayload(
        UUID tenantId,
        UUID incidentId,
        String subject,
        String message,
        String recipientEmail,
        Instant timestamp
) {
}
