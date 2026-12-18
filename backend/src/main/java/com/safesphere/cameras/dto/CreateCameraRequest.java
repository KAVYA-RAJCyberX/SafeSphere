package com.safesphere.cameras.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateCameraRequest(
        @NotNull UUID siteId,
        @NotBlank @Size(max = 255) String name,
        @NotBlank String rtspUrlEncrypted,
        @Size(max = 255) String zoneName
) {
}
