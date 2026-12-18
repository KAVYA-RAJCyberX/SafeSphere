package com.safesphere;

import com.safesphere.audit.AuditLogRepository;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.licensing.Licence;
import com.safesphere.licensing.LicenceModule;
import com.safesphere.licensing.LicenceRepository;
import com.safesphere.licensing.LicenceService;
import com.safesphere.licensing.dto.CreateLicenceRequest;
import com.safesphere.licensing.dto.ExtendLicenceRequest;
import com.safesphere.licensing.dto.LicenceResponse;
import com.safesphere.licensing.dto.LicenceValidationResponse;
import com.safesphere.licensing.dto.SignedLicenceFile;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Set;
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
class LicenceServiceIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private LicenceService licenceService;
    @Autowired
    private LicenceRepository licenceRepository;
    @Autowired
    private SiteRepository siteRepository;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Tenant tenant;
    private Site site;
    private User platformAdmin;
    private User tenantAdmin;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        licenceRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        tenantRepository.deleteAll();

        tenant = new Tenant();
        tenant.setName("Licence Test Co");
        tenant.setSlug("licence-co-" + UUID.randomUUID().toString().substring(0, 8));
        tenant.setStatus("ACTIVE");
        tenant = tenantRepository.save(tenant);

        site = new Site();
        site.setTenantId(tenant.getId());
        site.setName("Main Warehouse");
        site.setStatus("ACTIVE");
        site = siteRepository.save(site);

        platformAdmin = createUser("plat@safesphere.test", Role.PLATFORM_ADMIN);
        tenantAdmin = createUser("admin@licence.test", Role.TENANT_ADMIN);
    }

    @Test
    void expiredLicenceGracePeriodAndDisabledModulesAfterSevenDays() {
        String platToken = loginAs(platformAdmin);
        LocalDate today = LocalDate.now();

        CreateLicenceRequest req = new CreateLicenceRequest(
                tenant.getId(),
                site.getId(),
                25,
                Set.of(LicenceModule.PPE, LicenceModule.FIRE_SMOKE, LicenceModule.ZONE, LicenceModule.VEHICLE),
                today.minusMonths(6),
                today.minusDays(3)
        );
        ResponseEntity<LicenceResponse> created = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(req, platToken),
                LicenceResponse.class
        );
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID licenceId = created.getBody().id();

        SignedLicenceFile signedFile = restTemplate.exchange(
                "/api/v1/licences/" + licenceId + "/signed-file",
                HttpMethod.GET,
                bearer(null, platToken),
                SignedLicenceFile.class
        ).getBody();
        assertThat(signedFile).isNotNull();

        // Day +3 after expiry -> within 7-day grace period, modules enabled
        LicenceValidationResponse grace = licenceService.validateSignedLicence(signedFile, today);
        assertThat(grace.valid()).isTrue();
        assertThat(grace.inGracePeriod()).isTrue();
        assertThat(grace.status()).isEqualTo("GRACE_PERIOD");
        assertThat(grace.enabledModules()).containsExactlyInAnyOrder("FIRE_SMOKE", "PPE", "VEHICLE", "ZONE");

        // Day +8 after expiry -> past 7-day grace period, modules disabled
        LicenceValidationResponse expired = licenceService.validateSignedLicence(signedFile, today.plusDays(5));
        assertThat(expired.valid()).isFalse();
        assertThat(expired.status()).isEqualTo("EXPIRED");
        assertThat(expired.enabledModules()).isEmpty();
    }

    @Test
    void suspendedLicenceIsRejectedByValidationEndpoint() {
        String platToken = loginAs(platformAdmin);
        String tenantToken = loginAs(tenantAdmin);
        LocalDate today = LocalDate.now();

        CreateLicenceRequest req = new CreateLicenceRequest(
                tenant.getId(),
                site.getId(),
                10,
                Set.of(LicenceModule.PPE, LicenceModule.ZONE),
                today.minusDays(10),
                today.plusDays(90)
        );

        // Tenant admin cannot create licence
        ResponseEntity<String> forbidden = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(req, tenantToken),
                String.class
        );
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        LicenceResponse created = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(req, platToken),
                LicenceResponse.class
        ).getBody();
        assertThat(created).isNotNull();

        SignedLicenceFile signedFile = restTemplate.exchange(
                "/api/v1/licences/" + created.id() + "/signed-file",
                HttpMethod.GET,
                bearer(null, platToken),
                SignedLicenceFile.class
        ).getBody();

        // Valid before suspension
        ResponseEntity<LicenceValidationResponse> validResp = restTemplate.postForEntity(
                "/api/v1/licences/validate",
                signedFile,
                LicenceValidationResponse.class
        );
        assertThat(validResp.getBody().valid()).isTrue();

        // Suspend as platform admin
        ResponseEntity<LicenceResponse> suspended = restTemplate.exchange(
                "/api/v1/licences/" + created.id() + "/suspend",
                HttpMethod.POST,
                bearer(null, platToken),
                LicenceResponse.class
        );
        assertThat(suspended.getBody().status()).isEqualTo("SUSPENDED");

        // Old signed file is now rejected because DB status is SUSPENDED
        ResponseEntity<LicenceValidationResponse> afterSuspend = restTemplate.postForEntity(
                "/api/v1/licences/validate",
                signedFile,
                LicenceValidationResponse.class
        );
        assertThat(afterSuspend.getBody().valid()).isFalse();
        assertThat(afterSuspend.getBody().status()).isEqualTo("SUSPENDED");
        assertThat(afterSuspend.getBody().enabledModules()).isEmpty();
    }

    @Test
    void tamperedLicenceFileIsRejected() {
        String platToken = loginAs(platformAdmin);
        LocalDate today = LocalDate.now();

        LicenceResponse created = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(new CreateLicenceRequest(tenant.getId(), site.getId(), 5, Set.of(LicenceModule.PPE), today, today.plusDays(60)), platToken),
                LicenceResponse.class
        ).getBody();

        SignedLicenceFile signed = restTemplate.exchange(
                "/api/v1/licences/" + created.id() + "/signed-file",
                HttpMethod.GET,
                bearer(null, platToken),
                SignedLicenceFile.class
        ).getBody();

        // Tamper with maxCameras inside the Base64 payload without re-signing
        String json = new String(Base64.getDecoder().decode(signed.payloadBase64()), StandardCharsets.UTF_8);
        String tamperedJson = json.replace("\"maxCameras\":5", "\"maxCameras\":500");
        SignedLicenceFile tampered = new SignedLicenceFile(
                Base64.getEncoder().encodeToString(tamperedJson.getBytes(StandardCharsets.UTF_8)),
                signed.signatureBase64(),
                signed.algorithm()
        );

        ResponseEntity<LicenceValidationResponse> resp = restTemplate.postForEntity(
                "/api/v1/licences/validate",
                tampered,
                LicenceValidationResponse.class
        );
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().valid()).isFalse();
        assertThat(resp.getBody().status()).isEqualTo("INVALID_SIGNATURE");
        assertThat(resp.getBody().enabledModules()).isEmpty();
    }

    @Test
    void scheduledJobFlagsLicencesExpiringWithinThirtyDaysAndExtendClearsFlag() {
        String platToken = loginAs(platformAdmin);
        LocalDate today = LocalDate.now();

        LicenceResponse soon = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(new CreateLicenceRequest(tenant.getId(), site.getId(), 5, Set.of(LicenceModule.PPE), today.minusDays(10), today.plusDays(20)), platToken),
                LicenceResponse.class
        ).getBody();

        LicenceResponse far = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(new CreateLicenceRequest(tenant.getId(), site.getId(), 5, Set.of(LicenceModule.ZONE), today.minusDays(10), today.plusDays(45)), platToken),
                LicenceResponse.class
        ).getBody();

        int flagged = licenceService.flagExpiringSoonLicences(today);
        assertThat(flagged).isEqualTo(1);

        Licence soonEntity = licenceRepository.findById(soon.id()).orElseThrow();
        Licence farEntity = licenceRepository.findById(far.id()).orElseThrow();
        assertThat(soonEntity.getExpiringSoonFlaggedAt()).isNotNull();
        assertThat(farEntity.getExpiringSoonFlaggedAt()).isNull();

        // Extend beyond 30 days clears the flag
        ResponseEntity<LicenceResponse> extended = restTemplate.exchange(
                "/api/v1/licences/" + soon.id() + "/extend",
                HttpMethod.POST,
                bearer(new ExtendLicenceRequest(today.plusDays(90)), platToken),
                LicenceResponse.class
        );
        assertThat(extended.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(extended.getBody().expiringSoonFlaggedAt()).isNull();
    }

    private String loginAs(User user) {
        ResponseEntity<TokenResponse> resp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(user.getEmail(), PASSWORD, tenant.getSlug()),
                TokenResponse.class
        );
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody().accessToken();
    }

    private <T> HttpEntity<T> bearer(T body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    private User createUser(String email, Role role) {
        User u = new User();
        u.setTenantId(tenant.getId());
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setRole(role);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder().requestFactory(JdkClientHttpRequestFactory.class);
        }
    }
}
