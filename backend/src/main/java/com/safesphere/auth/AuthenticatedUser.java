package com.safesphere.auth;

import java.util.UUID;

/**
 * Authenticated user principal extracted from a verified JWT access token.
 */
public record AuthenticatedUser(
        UUID userId,
        UUID tenantId,
        Role role,
        String email
) {
}
