package com.safesphere.licensing.dto;

import jakarta.validation.constraints.NotBlank;

public record SignedLicenceFile(
        @NotBlank String payloadBase64,
        @NotBlank String signatureBase64,
        @NotBlank String algorithm
) {
}
