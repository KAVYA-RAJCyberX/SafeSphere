package com.safesphere.auth.dto;

import com.safesphere.auth.Role;

import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        UUID tenantId,
        String email,
        Role role
) {
}
