package com.safesphere.common.exception;

import java.time.Instant;

/**
 * Consistent JSON error payload returned for all API exceptions.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path
) {
}
