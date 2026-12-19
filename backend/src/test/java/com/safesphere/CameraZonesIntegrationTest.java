package com.safesphere;

import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraController;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.CameraZoneRuleType;
import com.safesphere.cameras.PolygonPoint;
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
class CameraZonesIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private CameraRepository cameraRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void tenantCanSaveZonesAndOtherTenantGetsNotFound() {
        Tenant tA = saveTenant("Zone Co A", "zone-a-" + shortId());
        Tenant tB = saveTenant("Zone Co B", "zone-b-" + shortId());
        User uA = saveUser(tA.getId(), "a-" + shortId() + "@zone.test");
        User uB = saveUser(tB.getId(), "b-" + shortId() + "@zone.test");

        Site sA = saveSite(tA.getId(), "Site A");
        Camera cA = saveCamera(tA.getId(), sA.getId(), "Cam A");

        String tokenA = login(uA.getEmail(), tA.getSlug());
        String tokenB = login(uB.getEmail(), tB.getSlug());

        var req = new CameraController.CreateZoneRequest(
                "Restricted Bay",
                CameraZoneRuleType.RESTRICTED_AREA,
                List.of(new PolygonPoint(0.1, 0.1), new PolygonPoint(0.9, 0.1), new PolygonPoint(0.9, 0.9))
        );

        ResponseEntity<CameraController.ZoneResponse> created = restTemplate.exchange(
                "/api/v1/cameras/" + cA.getId() + "/zones",
                HttpMethod.POST,
                bearer(req, tokenA),
                CameraController.ZoneResponse.class
        );
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().polygonPoints()).hasSize(3);

        // Tenant B cannot read Tenant A's camera zones
        ResponseEntity<String> crossTenant = restTemplate.exchange(
                "/api/v1/cameras/" + cA.getId() + "/zones",
                HttpMethod.GET,
                bearer(null, tokenB),
                String.class
        );
        assertThat(crossTenant.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private Tenant saveTenant(String name, String slug) {
        Tenant t = new Tenant();
        t.setName(name);
        t.setSlug(slug);
        t.setStatus("ACTIVE");
        return tenantRepository.save(t);
    }

    private Site saveSite(UUID tenantId, String name) {
        Site s = new Site();
        s.setTenantId(tenantId);
        s.setName(name);
        s.setStatus("ACTIVE");
        return siteRepository.save(s);
    }

    private Camera saveCamera(UUID tenantId, UUID siteId, String name) {
        Camera c = new Camera();
        c.setTenantId(tenantId);
        c.setSiteId(siteId);
        c.setName(name);
        c.setRtspUrlEncrypted("enc://rtsp");
        c.setStatus("ACTIVE");
        return cameraRepository.save(c);
    }

    private User saveUser(UUID tenantId, String email) {
        User u = new User();
        u.setTenantId(tenantId);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setRole(Role.TENANT_ADMIN);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private String login(String email, String slug) {
        return restTemplate.postForEntity("/api/v1/auth/login", new LoginRequest(email, PASSWORD, slug), TokenResponse.class)
                .getBody().accessToken();
    }

    private <T> HttpEntity<T> bearer(T body, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return new HttpEntity<>(body, h);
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
