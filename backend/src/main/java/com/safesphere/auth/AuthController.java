package com.safesphere.auth;

import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.LogoutRequest;
import com.safesphere.auth.dto.RefreshRequest;
import com.safesphere.auth.dto.RegisterFirstAdminRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.auth.dto.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "JWT authentication, refresh tokens, logout, and tenant onboarding")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register-first-admin")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Register a tenant and its first TENANT_ADMIN (platform admin only)")
    public ResponseEntity<UserProfileResponse> registerFirstAdmin(
            @Valid @RequestBody RegisterFirstAdminRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest
    ) {
        UserProfileResponse response = authService.registerFirstAdmin(request, principal, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Authenticate and obtain JWT access and refresh tokens")
    public ResponseEntity<TokenResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.login(request, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Rotate a refresh token and receive a new token pair")
    public ResponseEntity<TokenResponse> refresh(
            @Valid @RequestBody RefreshRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken(), httpRequest.getRemoteAddr()));
    }

    @PostMapping("/logout")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Revoke refresh token(s) and end session")
    public ResponseEntity<Void> logout(
            @RequestBody(required = false) LogoutRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest
    ) {
        String rawToken = request != null ? request.refreshToken() : null;
        authService.logout(principal, rawToken, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<UserProfileResponse> me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(new UserProfileResponse(
                principal.userId(),
                principal.tenantId(),
                principal.email(),
                principal.role()
        ));
    }
}
