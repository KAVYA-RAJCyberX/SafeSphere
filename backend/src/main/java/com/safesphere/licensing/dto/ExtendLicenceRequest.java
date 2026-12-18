package com.safesphere.licensing.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record ExtendLicenceRequest(
        @NotNull LocalDate newExpiryDate
) {
}
