package com.safesphere.subscriptions.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyApplyCommandRequest(
        @NotBlank String payloadBase64,
        @NotBlank String signatureBase64,
        @NotBlank String algorithm
) {
}
