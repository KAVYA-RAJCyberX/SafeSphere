package com.safesphere.incidents.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record EdgeEventRequest(
        @NotNull UUID cameraId,
        @NotBlank @Size(max = 100) String type,
        @NotBlank @Size(max = 255) String zoneName,
        @DecimalMin("0.0") @DecimalMax("1.0") double confidence,
        @NotNull Instant timestamp,
        @NotNull Map<String, Double> bbox,
        @Size(max = 1024) String evidencePath
) {
}
