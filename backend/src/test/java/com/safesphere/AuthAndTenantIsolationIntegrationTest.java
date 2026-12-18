package com.safesphere;

import com.safesphere.audit.AuditLog;
import com.safesphere.audit.AuditLogRepository;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.auth.JwtService;
import com.safesphere.auth.LoginRateLimiter;
import com.safesphere.auth.RefreshToken;
import com.safesphere.auth.RefreshTokenRepository;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.LogoutRequest;
import com.safesphere.auth.dto.RefreshRequest;
import com.safesphere.auth.dto.RegisterFirstAdminRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.auth.dto.UserProfileResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.dto.CameraResponse;
import com.safesphere.cameras.dto.CreateCameraRequest;
import com.safesphere.sites.Site;
import com.safesphere.sites.SiteRepository;
import com.safesphere.tenants.Tenant;
import com.safesphere.tenants.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "REDIS_HOST=localhost",
                "REDIS_PORT=6379",
                "REDIS_PASSWORD=test",
                "JWT_SECRET=test-only-jwt-secret-key-at-least-32-bytes-long",
                "RTSP_ENCRYPTION_KEY=test-only-rtsp-encryption-key-123"
        }
)
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
class AuthAndTenantIsolationIntegrationTest {

    private static final String STRONG_PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private SiteRepository siteRepository;
    @Autowired
    private CameraRepository cameraRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private LoginRateLimiter loginRateLimiter;

    private Tenant tenantA;
    private Tenant tenantB;
    private Site siteA;
    private Site siteB;
    private Camera cameraA;
    private Camera cameraB;

    private User platformAdmin;
    private User tenantAAdmin;
    private User tenantASiteManager;
    private User tenantASafetyOfficer;
    private User tenantAViewer;
    private User tenantBAdmin;

    @BeforeEach
    void setUp() {
        loginRateLimiter.resetAll();
        auditLogRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        cameraRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        tenantRepository.deleteAll();

        tenantA = createTenant("Tenant Alpha", "tenant-alpha-" + shortId());
        tenantB = createTenant("Tenant Beta", "tenant-beta-" + shortId());

        siteA = createSite(tenantA.getId(), "Plant A");
        siteB = createSite(tenantB.getId(), "Plant B");

        cameraA = createCamera(tenantA.getId(), siteA.getId(), "Gate A Cam");
        cameraB = createCamera(tenantB.getId(), siteB.getId(), "Gate B Cam");

        platformAdmin = createUser(tenantA.getId(), "platform@safesphere.test", Role.PLATFORM_ADMIN);
        tenantAAdmin = createUser(tenantA.getId(), "admin@alpha.test", Role.TENANT_ADMIN);
        tenantASiteManager = createUser(tenantA.getId(), "manager@alpha.test", Role.SITE_MANAGER);
        tenantASafetyOfficer = createUser(tenantA.getId(), "officer@alpha.test", Role.SAFETY_OFFICER);
        tenantAViewer = createUser(tenantA.getId(), "viewer@alpha.test", Role.VIEWER);
        tenantBAdmin = createUser(tenantB.getId(), "admin@beta.test", Role.TENANT_ADMIN);
    }

    @Test
    void loginRefreshLogoutLifecycleAndHashedTokenStorage() {
        ResponseEntity<TokenResponse> loginResp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(tenantAAdmin.getEmail(), STRONG_PASSWORD, tenantA.getSlug()),
                TokenResponse.class
        );
        assertThat(loginResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        TokenResponse tokens = loginResp.getBody();
        assertThat(tokens).isNotNull();
        assertThat(tokens.tokenType()).isEqualTo("Bearer");
        assertThat(tokens.expiresInSeconds()).isEqualTo(900L);

        // Verify JWT claims
        AuthenticatedUser claims = jwtService.parseAccessToken(tokens.accessToken());
        assertThat(claims.userId()).isEqualTo(tenantAAdmin.getId());
        assertThat(claims.tenantId()).isEqualTo(tenantA.getId());
        assertThat(claims.role()).isEqualTo(Role.TENANT_ADMIN);

        // Verify refresh token is stored hashed, never raw
        List<RefreshToken> stored = refreshTokenRepository.findAll();
        assertThat(stored).hasSize(1);
        assertThat(stored.get(0).getTokenHash()).isNotEqualTo(tokens.refreshToken());
        assertThat(stored.get(0).getTokenHash()).isEqualTo(jwtService.hashToken(tokens.refreshToken()));

        // Verify protected /me endpoint
        ResponseEntity<UserProfileResponse> meResp = restTemplate.exchange(
                "/api/v1/auth/me",
                HttpMethod.GET,
                bearerEntity(null, tokens.accessToken()),
                UserProfileResponse.class
        );
        assertThat(meResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(meResp.getBody().email()).isEqualTo(tenantAAdmin.getEmail());

        // Refresh rotates token
        ResponseEntity<TokenResponse> refreshResp = restTemplate.postForEntity(
                "/api/v1/auth/refresh",
                new RefreshRequest(tokens.refreshToken()),
                TokenResponse.class
        );
        assertThat(refreshResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        TokenResponse rotated = refreshResp.getBody();
        assertThat(rotated).isNotNull();
        assertThat(rotated.refreshToken()).isNotEqualTo(tokens.refreshToken());

        // Old refresh token is rejected
        ResponseEntity<String> reuseOld = restTemplate.postForEntity(
                "/api/v1/auth/refresh",
                new RefreshRequest(tokens.refreshToken()),
                String.class
        );
        assertThat(reuseOld.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Logout revokes new refresh token
        ResponseEntity<Void> logoutResp = restTemplate.exchange(
                "/api/v1/auth/logout",
                HttpMethod.POST,
                bearerEntity(new LogoutRequest(rotated.refreshToken()), rotated.accessToken()),
                Void.class
        );
        assertThat(logoutResp.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> afterLogout = restTemplate.postForEntity(
                "/api/v1/auth/refresh",
                new RefreshRequest(rotated.refreshToken()),
                String.class
        );
        assertThat(afterLogout.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Verify LOGIN_SUCCESS audit entry
        List<AuditLog> loginAudits = auditLogRepository.findAllByTenantIdAndAction(tenantA.getId(), "LOGIN_SUCCESS");
        assertThat(loginAudits).isNotEmpty();
    }

    @Test
    void loginRateLimiterBlocksAfterFiveFailedAttemptsAndAuditsFailures() {
        for (int i = 0; i < 5; i++) {
            ResponseEntity<String> failed = restTemplate.postForEntity(
                    "/api/v1/auth/login",
                    new LoginRequest(tenantAAdmin.getEmail(), "WrongPass@123", tenantA.getSlug()),
                    String.class
            );
            assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        ResponseEntity<String> blocked = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(tenantAAdmin.getEmail(), STRONG_PASSWORD, tenantA.getSlug()),
                String.class
        );
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        List<AuditLog> failedAudits = auditLogRepository.findAllByTenantIdAndAction(tenantA.getId(), "LOGIN_FAILED");
        assertThat(failedAudits).hasSize(5);
    }

    @Test
    void tenantACannotReadTenantBCameraAndListIsTenantScoped() {
        String tenantAToken = loginAs(tenantAAdmin, tenantA.getSlug());

        // Reading Tenant B camera directly returns 404
        ResponseEntity<String> crossTenant = restTemplate.exchange(
                "/api/v1/cameras/" + cameraB.getId(),
                HttpMethod.GET,
                bearerEntity(null, tenantAToken),
                String.class
        );
        assertThat(crossTenant.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Listing cameras only returns Tenant A's camera
        ResponseEntity<CameraResponse[]> listResp = restTemplate.exchange(
                "/api/v1/cameras",
                HttpMethod.GET,
                bearerEntity(null, tenantAToken),
                CameraResponse[].class
        );
        assertThat(listResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResp.getBody()).hasSize(1);
        assertThat(listResp.getBody()[0].id()).isEqualTo(cameraA.getId());
        assertThat(listResp.getBody()[0].tenantId()).isEqualTo(tenantA.getId());

        // Tenant B admin can read Tenant B's camera
        String tenantBToken = loginAs(tenantBAdmin, tenantB.getSlug());
        ResponseEntity<CameraResponse> ownCam = restTemplate.exchange(
                "/api/v1/cameras/" + cameraB.getId(),
                HttpMethod.GET,
                bearerEntity(null, tenantBToken),
                CameraResponse.class
        );
        assertThat(ownCam.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ownCam.getBody().id()).isEqualTo(cameraB.getId());
    }

    @Test
    void registerFirstAdminRequiresPlatformAdminAndWeakPasswordRejected() {
        String platformToken = loginAs(platformAdmin, tenantA.getSlug());
        String newSlug = "new-factory-" + shortId();

        // Weak password rejected
        ResponseEntity<String> weakResp = restTemplate.exchange(
                "/api/v1/auth/register-first-admin",
                HttpMethod.POST,
                bearerEntity(new RegisterFirstAdminRequest("New Factory", newSlug, "boss@new.test", "weak"), platformToken),
                String.class
        );
        assertThat(weakResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Valid request succeeds
        ResponseEntity<UserProfileResponse> created = restTemplate.exchange(
                "/api/v1/auth/register-first-admin",
                HttpMethod.POST,
                bearerEntity(new RegisterFirstAdminRequest("New Factory", newSlug, "boss@new.test", STRONG_PASSWORD), platformToken),
                UserProfileResponse.class
        );
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().role()).isEqualTo(Role.TENANT_ADMIN);

        // Password stored as BCrypt hash
        User savedAdmin = userRepository.findById(created.getBody().id()).orElseThrow();
        assertThat(savedAdmin.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches(STRONG_PASSWORD, savedAdmin.getPasswordHash())).isTrue();
    }

    @Test
    void roleBasedAccessControlEnforcedForEveryRoleAndDeniedAttemptsAudited() {
        CreateCameraRequest newCam = new CreateCameraRequest(siteA.getId(), "New Cam", "enc://rtsp", "Zone 1");
        RegisterFirstAdminRequest regReq = new RegisterFirstAdminRequest("Forbidden Co", "forbid-" + shortId(), "x@f.test", STRONG_PASSWORD);

        // PLATFORM_ADMIN: can register-first-admin, read & create cameras
        String platToken = loginAs(platformAdmin, tenantA.getSlug());
        assertThat(postCamera(platToken, newCam).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(getCamera(platToken, cameraA.getId()).getStatusCode()).isEqualTo(HttpStatus.OK);

        // TENANT_ADMIN: cannot register-first-admin, can read & create cameras
        String adminToken = loginAs(tenantAAdmin, tenantA.getSlug());
        assertThat(postRegister(adminToken, regReq).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(postCamera(adminToken, newCam).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(getCamera(adminToken, cameraA.getId()).getStatusCode()).isEqualTo(HttpStatus.OK);

        // SITE_MANAGER: cannot register-first-admin, can read & create cameras
        String mgrToken = loginAs(tenantASiteManager, tenantA.getSlug());
        assertThat(postRegister(mgrToken, regReq).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(postCamera(mgrToken, newCam).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(getCamera(mgrToken, cameraA.getId()).getStatusCode()).isEqualTo(HttpStatus.OK);

        // SAFETY_OFFICER: cannot register-first-admin, cannot create cameras, can read cameras
        String officerToken = loginAs(tenantASafetyOfficer, tenantA.getSlug());
        assertThat(postRegister(officerToken, regReq).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(postCamera(officerToken, newCam).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(getCamera(officerToken, cameraA.getId()).getStatusCode()).isEqualTo(HttpStatus.OK);

        // VIEWER: cannot register-first-admin, cannot create cameras, can read cameras
        String viewerToken = loginAs(tenantAViewer, tenantA.getSlug());
        assertThat(postRegister(viewerToken, regReq).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(postCamera(viewerToken, newCam).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(getCamera(viewerToken, cameraA.getId()).getStatusCode()).isEqualTo(HttpStatus.OK);

        // Verify PERMISSION_DENIED audit logs were recorded
        List<AuditLog> deniedLogs = auditLogRepository.findAllByTenantIdAndAction(tenantA.getId(), "PERMISSION_DENIED");
        assertThat(deniedLogs).hasSizeGreaterThanOrEqualTo(6);
    }

    private ResponseEntity<String> postRegister(String token, RegisterFirstAdminRequest req) {
        return restTemplate.exchange("/api/v1/auth/register-first-admin", HttpMethod.POST, bearerEntity(req, token), String.class);
    }

    private ResponseEntity<String> postCamera(String token, CreateCameraRequest req) {
        return restTemplate.exchange("/api/v1/cameras", HttpMethod.POST, bearerEntity(req, token), String.class);
    }

    private ResponseEntity<String> getCamera(String token, UUID id) {
        return restTemplate.exchange("/api/v1/cameras/" + id, HttpMethod.GET, bearerEntity(null, token), String.class);
    }

    private String loginAs(User user, String tenantSlug) {
        ResponseEntity<TokenResponse> resp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(user.getEmail(), STRONG_PASSWORD, tenantSlug),
                TokenResponse.class
        );
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody().accessToken();
    }

    private <T> HttpEntity<T> bearerEntity(T body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    private Tenant createTenant(String name, String slug) {
        Tenant t = new Tenant();
        t.setName(name);
        t.setSlug(slug);
        t.setStatus("ACTIVE");
        return tenantRepository.save(t);
    }

    private Site createSite(UUID tenantId, String name) {
        Site s = new Site();
        s.setTenantId(tenantId);
        s.setName(name);
        s.setStatus("ACTIVE");
        return siteRepository.save(s);
    }

    private Camera createCamera(UUID tenantId, UUID siteId, String name) {
        Camera c = new Camera();
        c.setTenantId(tenantId);
        c.setSiteId(siteId);
        c.setName(name);
        c.setRtspUrlEncrypted("enc://rtsp/test");
        c.setStatus("ACTIVE");
        return cameraRepository.save(c);
    }

    private User createUser(UUID tenantId, String email, Role role) {
        User u = new User();
        u.setTenantId(tenantId);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(STRONG_PASSWORD));
        u.setRole(role);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder().requestFactory(JdkClientHttpRequestFactory.class);
        }
    }
}
