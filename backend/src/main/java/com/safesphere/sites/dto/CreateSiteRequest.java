package com.safesphere.sites.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSiteRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 500) String location,
        @Size(max = 64) String timezone
) {
}
