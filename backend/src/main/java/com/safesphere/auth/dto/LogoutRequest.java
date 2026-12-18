package com.safesphere.auth.dto;

public record LogoutRequest(
        String refreshToken
) {
}
