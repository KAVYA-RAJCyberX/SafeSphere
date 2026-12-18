package com.safesphere.tenants.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTenantRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 100)
        @Pattern(regexp = "^[a-z0-9-]+$", message = "must use lowercase letters, digits, and hyphens")
        String slug
) {
}
