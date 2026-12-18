package com.safesphere.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterFirstAdminRequest(
        @NotBlank @Size(max = 255) String tenantName,
        @NotBlank @Size(max = 100) @Pattern(regexp = "^[a-z0-9-]+$", message = "must contain only lowercase letters, digits, and hyphens") String tenantSlug,
        @NotBlank @Email @Size(max = 255) String adminEmail,
        @NotBlank
        @Size(min = 10, max = 128, message = "must be between 10 and 128 characters")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^a-zA-Z0-9]).+$",
                message = "must include uppercase, lowercase, digit, and special character"
        )
        String password
) {
}
