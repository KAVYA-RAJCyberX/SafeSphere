package com.safesphere.subscriptions.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RemoteCommandResponse(
        UUID id,
        UUID tenantId,
        UUID subscriptionId,
        String installationId,
        String commandType,
        Map<String, Object> payload,
        String payloadBase64,
        String signatureBase64,
        String algorithm,
        String nonce,
        UUID issuedBy,
        Instant issuedAt,
        Instant expiresAt,
        String status,
        String previousState,
        String newState,
        Instant appliedAt,
        String resultMessage,
        Instant createdAt
) {
}
