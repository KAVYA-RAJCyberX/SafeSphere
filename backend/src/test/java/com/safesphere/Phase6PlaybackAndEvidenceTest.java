package com.safesphere;

import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraController;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.common.security.RtspEncryptionService;
import com.safesphere.common.storage.MinioPresignService;
import com.safesphere.incidents.DetectionEvent;
import com.safesphere.incidents.DetectionEventRepository;
import com.safesphere.incidents.Incident;
import com.safesphere.incidents.IncidentRepository;
import com.safesphere.sites.Site;
import com.safesphere.sites.SiteRepository;
import com.safesphere.tenants.Tenant;
import com.safesphere.tenants.TenantRepository;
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

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "REDIS_HOST=localhost",
                "REDIS_PORT=6379",
                "REDIS_PASSWORD=test",
                "JWT_SECRET=test-only-jwt-secret-key-at-least-32-bytes-long",
                "RTSP_ENCRYPTION_KEY=test-only-rtsp-encryption-key-123",
                "MINIO_ENDPOINT=http://localhost:9000",
                "MINIO_BUCKET=safesphere-evidence",
                "MINIO_ACCESS_KEY=test-minio-access",
                "MINIO_SECRET_KEY=test-minio-secret"
        }
)
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
class Phase6PlaybackAndEvidenceTest {

    private static final String PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private CameraRepository cameraRepository;
    @Autowired private DetectionEventRepository detectionEventRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RtspEncryptionService rtspEncryptionService;
    @Autowired private MinioPresignService minioPresignService;

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder()
                    .requestFactory(() -> new JdkClientHttpRequestFactory());
        }
    }

    @Test
    void playbackHidesRtspSecretsAndEvidenceUrlsAreTenantScopedAndSigV4Signed() {
        Tenant tenantA = createTenant("Plant A", "plant-a-" + UUID.randomUUID().toString().substring(0, 6));
        Tenant tenantB = createTenant("Plant B", "plant-b-" + UUID.randomUUID().toString().substring(0, 6));

        User userA = createUser(tenantA.getId(), "usera-" + UUID.randomUUID() + "@safesphere.local", Role.TENANT_ADMIN);
        User userB = createUser(tenantB.getId(), "userb-" + UUID.randomUUID() + "@safesphere.local", Role.TENANT_ADMIN);

        Site siteA = new Site();
        siteA.setTenantId(tenantA.getId());
        siteA.setName("Gate 1");
        siteA.setStatus("ACTIVE");
        siteA = siteRepository.save(siteA);

        Camera camA = new Camera();
        camA.setTenantId(tenantA.getId());
        camA.setSiteId(siteA.getId());
        camA.setName("Cam Secret");
        camA.setRtspUrlEncrypted(rtspEncryptionService.encrypt("rtsp://admin:supersecret@10.0.0.5:554/stream1"));
        camA.setStatus("ACTIVE");
        camA = cameraRepository.save(camA);

        DetectionEvent eventA = new DetectionEvent();
        eventA.setTenantId(tenantA.getId());
        eventA.setCameraId(camA.getId());
        eventA.setType("ZONE_INTRUSION");
        eventA.setZoneName("Restricted A");
        eventA.setConfidence(0.91);
        eventA.setEventTimestamp(Instant.now());
        eventA.setBbox(Map.of("x", 10.0, "y", 20.0, "w", 100.0, "h", 200.0));
        eventA.setEvidencePath(camA.getId() + "/snap-001.jpg");
        eventA = detectionEventRepository.save(eventA);

        Incident incA = new Incident();
        incA.setTenantId(tenantA.getId());
        incA.setEventId(eventA.getId());
        incA = incidentRepository.save(incA);

        HttpHeaders headersA = bearer(login(userA.getEmail(), tenantA.getSlug()));
        HttpHeaders headersB = bearer(login(userB.getEmail(), tenantB.getSlug()));

        // 1. Playback returns MediaMTX HLS/WebRTC URLs without leaking RTSP URL or credentials
        ResponseEntity<CameraController.CameraPlaybackResponse> playback = restTemplate.exchange(
                "/api/v1/cameras/" + camA.getId() + "/playback",
                HttpMethod.GET,
                new HttpEntity<>(headersA),
                CameraController.CameraPlaybackResponse.class
        );
        assertThat(playback.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(playback.getBody().hlsUrl()).contains("/cam-" + camA.getId() + "/index.m3u8");
        assertThat(playback.getBody().webrtcUrl()).contains("/cam-" + camA.getId());
        assertThat(playback.getBody().hlsUrl()).doesNotContain("rtsp://", "supersecret", "admin");

        // 2. Cross-tenant playback denied with 404
        ResponseEntity<String> crossPlayback = restTemplate.exchange(
                "/api/v1/cameras/" + camA.getId() + "/playback",
                HttpMethod.GET,
                new HttpEntity<>(headersB),
                String.class
        );
        assertThat(crossPlayback.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // 3. Evidence download URL is SigV4 signed and scoped to tenant A prefix
        ResponseEntity<MinioPresignService.PresignedUrlResult> evidenceResp = restTemplate.exchange(
                "/api/v1/incidents/" + incA.getId() + "/evidence-url",
                HttpMethod.GET,
                new HttpEntity<>(headersA),
                MinioPresignService.PresignedUrlResult.class
        );
        assertThat(evidenceResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(evidenceResp.getBody().configured()).isTrue();
        assertThat(evidenceResp.getBody().objectKey()).startsWith(tenantA.getId() + "/");
        assertThat(evidenceResp.getBody().url()).contains("X-Amz-Algorithm=AWS4-HMAC-SHA256", "X-Amz-Signature=");

        // 4. Cross-tenant evidence URL denied with 404
        ResponseEntity<String> crossEvidence = restTemplate.exchange(
                "/api/v1/incidents/" + incA.getId() + "/evidence-url",
                HttpMethod.GET,
                new HttpEntity<>(headersB),
                String.class
        );
        assertThat(crossEvidence.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // 5. Path traversal rejected
        assertThatThrownBy(() -> minioPresignService.sanitizeAndScopeKey(tenantA.getId(), "../other-tenant/secret.jpg"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Tenant createTenant(String name, String slug) {
        Tenant t = new Tenant();
        t.setName(name);
        t.setSlug(slug);
        t.setStatus("ACTIVE");
        return tenantRepository.save(t);
    }

    private User createUser(UUID tenantId, String email, Role role) {
        User u = new User();
        u.setTenantId(tenantId);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setRole(role);
        u.setMfaEnabled(false);
        return userRepository.save(u);
    }

    private String login(String email, String tenantSlug) {
        ResponseEntity<TokenResponse> resp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(email, PASSWORD, tenantSlug),
                TokenResponse.class
        );
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody().accessToken();
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
