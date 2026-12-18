package com.safesphere.auth;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.RegisterFirstAdminRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.auth.dto.UserProfileResponse;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.TooManyRequestsException;
import com.safesphere.tenants.Tenant;
import com.safesphere.tenants.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;
    private final AuditService auditService;

    @Transactional
    public UserProfileResponse registerFirstAdmin(
            RegisterFirstAdminRequest request,
            AuthenticatedUser actor,
            String clientIp
    ) {
        String slug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
        if (tenantRepository.findBySlug(slug).isPresent()) {
            throw new ConflictException("Tenant slug already exists: " + slug);
        }

        Tenant tenant = new Tenant();
        tenant.setName(request.tenantName().trim());
        tenant.setSlug(slug);
        tenant.setStatus("ACTIVE");
        tenant = tenantRepository.save(tenant);

        User admin = new User();
        admin.setTenantId(tenant.getId());
        admin.setEmail(request.adminEmail().trim().toLowerCase(Locale.ROOT));
        admin.setPasswordHash(passwordEncoder.encode(request.password()));
        admin.setRole(Role.TENANT_ADMIN);
        admin.setMfaEnabled(false);
        admin.setStatus("ACTIVE");
        admin = userRepository.save(admin);

        auditService.recordInCurrentTransaction(tenant.getId(), actor.userId(), "REGISTER_FIRST_ADMIN", "users", admin.getId(), clientIp);
        return new UserProfileResponse(admin.getId(), admin.getTenantId(), admin.getEmail(), admin.getRole());
    }

    @Transactional
    public TokenResponse login(LoginRequest request, String clientIp) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String rateLimitKey = buildRateLimitKey(email, request.tenantSlug());

        if (loginRateLimiter.isBlocked(rateLimitKey)) {
            resolveUser(email, request.tenantSlug()).ifPresent(u ->
                    auditService.record(u.getTenantId(), u.getId(), "LOGIN_FAILED_RATE_LIMITED", "users", u.getId(), clientIp)
            );
            throw new TooManyRequestsException("Too many failed login attempts. Try again in 15 minutes.");
        }

        Optional<User> userOpt = resolveUser(email, request.tenantSlug());
        if (userOpt.isEmpty() || !"ACTIVE".equalsIgnoreCase(userOpt.get().getStatus())) {
            loginRateLimiter.recordFailure(rateLimitKey);
            userOpt.ifPresent(u ->
                    auditService.record(u.getTenantId(), u.getId(), "LOGIN_FAILED", "users", u.getId(), clientIp)
            );
            throw new BadCredentialsException("Invalid email or password");
        }

        User user = userOpt.get();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(rateLimitKey);
            auditService.record(user.getTenantId(), user.getId(), "LOGIN_FAILED", "users", user.getId(), clientIp);
            throw new BadCredentialsException("Invalid email or password");
        }

        loginRateLimiter.recordSuccess(rateLimitKey);
        auditService.record(user.getTenantId(), user.getId(), "LOGIN_SUCCESS", "users", user.getId(), clientIp);
        return issueTokens(user);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken, String clientIp) {
        String tokenHash = jwtService.hashToken(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        Instant now = Instant.now();
        if (!existing.isActive(now)) {
            throw new BadCredentialsException("Refresh token is expired or revoked");
        }

        existing.setRevokedAt(now);
        refreshTokenRepository.save(existing);

        User user = userRepository.findByIdAndTenantId(existing.getUserId(), existing.getTenantId())
                .orElseThrow(() -> new BadCredentialsException("User not found for refresh token"));

        auditService.record(user.getTenantId(), user.getId(), "TOKEN_REFRESHED", "users", user.getId(), clientIp);
        return issueTokens(user);
    }

    @Transactional
    public void logout(AuthenticatedUser principal, String rawRefreshToken, String clientIp) {
        Instant now = Instant.now();
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = jwtService.hashToken(rawRefreshToken);
            refreshTokenRepository.findByTokenHash(tokenHash)
                    .filter(rt -> rt.getTenantId().equals(principal.tenantId()) && rt.getUserId().equals(principal.userId()))
                    .ifPresent(rt -> {
                        rt.setRevokedAt(now);
                        refreshTokenRepository.save(rt);
                    });
        } else {
            List<RefreshToken> activeTokens = refreshTokenRepository
                    .findAllByUserIdAndTenantIdAndRevokedAtIsNull(principal.userId(), principal.tenantId());
            for (RefreshToken token : activeTokens) {
                token.setRevokedAt(now);
            }
            refreshTokenRepository.saveAll(activeTokens);
        }
        auditService.record(principal.tenantId(), principal.userId(), "LOGOUT", "users", principal.userId(), clientIp);
    }

    private TokenResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = jwtService.generateRefreshTokenValue();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setTenantId(user.getTenantId());
        refreshToken.setUserId(user.getId());
        refreshToken.setTokenHash(jwtService.hashToken(rawRefreshToken));
        refreshToken.setExpiresAt(Instant.now().plus(jwtService.getRefreshTokenTtl()));
        refreshTokenRepository.save(refreshToken);

        return new TokenResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtService.getAccessTokenExpiresInSeconds()
        );
    }

    private Optional<User> resolveUser(String email, String tenantSlug) {
        if (tenantSlug != null && !tenantSlug.isBlank()) {
            Optional<Tenant> tenant = tenantRepository.findBySlug(tenantSlug.trim().toLowerCase(Locale.ROOT));
            if (tenant.isEmpty()) {
                return Optional.empty();
            }
            return userRepository.findByTenantIdAndEmailIgnoreCase(tenant.get().getId(), email);
        }
        List<User> matches = userRepository.findAllByEmailIgnoreCase(email);
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }

    private String buildRateLimitKey(String email, String tenantSlug) {
        if (tenantSlug != null && !tenantSlug.isBlank()) {
            return tenantSlug.trim().toLowerCase(Locale.ROOT) + ":" + email;
        }
        return email;
    }
}
