package com.safesphere.tenants.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTenantRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Pattern(regexp = "^(ACTIVE|SUSPENDED|DELETED)$") String status
) {
}
