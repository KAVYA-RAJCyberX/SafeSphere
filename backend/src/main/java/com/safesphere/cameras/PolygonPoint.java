package com.safesphere.cameras;

import jakarta.validation.constraints.NotNull;

/**
 * A single 2D coordinate vertex inside a camera zone polygon (normalized or pixel space).
 */
public record PolygonPoint(
        @NotNull Double x,
        @NotNull Double y
) {
}
