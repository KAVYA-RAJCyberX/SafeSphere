package com.safesphere;

import com.safesphere.auth.JwtService;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.CameraZone;
import com.safesphere.cameras.CameraZoneRepository;
import com.safesphere.cameras.CameraZoneRuleType;
import com.safesphere.cameras.EdgeDevice;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.cameras.PolygonPoint;
import com.safesphere.cameras.dto.CreateCameraRequest;
import com.safesphere.incidents.EdgeEventController;
import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.licensing.Licence;
import com.safesphere.licensing.LicenceRepository;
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
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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
class Phase1FixesIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private CameraRepository cameraRepository;
    @Autowired private CameraZoneRepository cameraZoneRepository;
    @Autowired private EdgeDeviceRepository edgeDeviceRepository;
    @Autowired private LicenceRepository licenceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @Test
    void licenceLimitEdgeConfigHeartbeatIdempotencyAndSiteFilterAllWork() {
        Tenant tenant = new Tenant();
        tenant.setName("P1 Factory");
        tenant.setSlug("p1-" + UUID.randomUUID().toString().substring(0, 8));
        tenant.setStatus("ACTIVE");
        tenant = tenantRepository.save(tenant);

        Site site1 = saveSite(tenant.getId(), "Site One");
        Site site2 = saveSite(tenant.getId(), "Site Two");

        User admin = new User();
        admin.setTenantId(tenant.getId());
        admin.setEmail("p1-" + UUID.randomUUID().toString().substring(0, 8) + "@test.local");
        admin.setPasswordHash(passwordEncoder.encode(PASSWORD));
        admin.setRole(Role.TENANT_ADMIN);
        admin.setStatus("ACTIVE");
        userRepository.save(admin);

        // Active licence allowing strictly 2 cameras
        Licence lic = new Licence();
        lic.setTenantId(tenant.getId());
        lic.setSiteId(site1.getId());
        lic.setMaxCameras(2);
        lic.setModules(List.of("ZONE", "PPE"));
        lic.setStartDate(LocalDate.now().minusDays(1));
        lic.setExpiryDate(LocalDate.now().plusDays(30));
        lic.setStatus("ACTIVE");
        licenceRepository.save(lic);

        String jwt = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(admin.getEmail(), PASSWORD, tenant.getSlug()),
                TokenResponse.class
        ).getBody().accessToken();

        // Cameras 1 & 2 succeed; Camera 3 is blocked by licence limit (409)
        var c1 = restTemplate.exchange("/api/v1/cameras", HttpMethod.POST,
                bearer(new CreateCameraRequest(site1.getId(), "Cam 1", "rtsp://secret:pass@host/1", "Z1"), jwt), String.class);
        var c2 = restTemplate.exchange("/api/v1/cameras", HttpMethod.POST,
                bearer(new CreateCameraRequest(site2.getId(), "Cam 2", "rtsp://secret:pass@host/2", "Z2"), jwt), String.class);
        var c3 = restTemplate.exchange("/api/v1/cameras", HttpMethod.POST,
                bearer(new CreateCameraRequest(site1.getId(), "Cam 3", "rtsp://secret:pass@host/3", "Z3"), jwt), String.class);
        assertThat(c1.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(c2.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(c3.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        Camera cam1 = cameraRepository.findAllByTenantIdAndSiteIdAndStatusNot(tenant.getId(), site1.getId(), "DELETED").get(0);
        CameraZone z = new CameraZone();
        z.setTenantId(tenant.getId());
        z.setCameraId(cam1.getId());
        z.setName("Zone A");
        z.setRuleType(CameraZoneRuleType.RESTRICTED_AREA);
        z.setPolygonPoints(List.of(new PolygonPoint(0.1, 0.1), new PolygonPoint(0.9, 0.1), new PolygonPoint(0.9, 0.9)));
        cameraZoneRepository.save(z);

        // Edge device token
        String rawEdgeToken = "p1-edge-token-" + UUID.randomUUID();
        EdgeDevice edge = new EdgeDevice();
        edge.setTenantId(tenant.getId());
        edge.setSiteId(site1.getId());
        edge.setName("Edge 1");
        edge.setTokenHash(jwtService.hashToken(rawEdgeToken));
        edge.setStatus("OFFLINE");
        edgeDeviceRepository.save(edge);

        HttpHeaders edgeHeaders = new HttpHeaders();
        edgeHeaders.set(EdgeEventController.EDGE_TOKEN_HEADER, rawEdgeToken);

        // Heartbeat updates ONLINE status and version
        var hbResp = restTemplate.exchange(
                "/api/v1/edge/heartbeat",
                HttpMethod.POST,
                new HttpEntity<>(new EdgeEventController.EdgeHeartbeatRequest("0.2.0", 12.5, 40.0, 55.0, null), edgeHeaders),
                EdgeEventController.EdgeHeartbeatResponse.class
        );
        assertThat(hbResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hbResp.getBody().status()).isEqualTo("ONLINE");

        // Config sync returns site1 cameras & zones without leaking secrets
        var cfgResp = restTemplate.exchange(
                "/api/v1/edge/config",
                HttpMethod.GET,
                new HttpEntity<>(edgeHeaders),
                String.class
        );
        assertThat(cfgResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cfgResp.getBody()).contains("Zone A");
        assertThat(cfgResp.getBody()).doesNotContain("secret:pass");
        assertThat(cfgResp.getBody()).doesNotContain("rtsp://");

        // Idempotency-Key deduplicates even outside 60s window
        String idemKey = "evt-idem-" + UUID.randomUUID();
        HttpHeaders evHeaders = new HttpHeaders();
        evHeaders.set(EdgeEventController.EDGE_TOKEN_HEADER, rawEdgeToken);
        evHeaders.set(EdgeEventController.IDEMPOTENCY_KEY_HEADER, idemKey);

        Instant earlier = Instant.now().minus(10, ChronoUnit.MINUTES);
        var e1 = restTemplate.postForEntity("/api/v1/edge/events",
                new HttpEntity<>(new EdgeEventRequest(cam1.getId(), "ZONE_INTRUSION", "Zone A", 0.9, earlier, Map.of("x", 0.1, "y", 0.1, "w", 0.2, "h", 0.4), "s3://ev.jpg"), evHeaders),
                EdgeEventResponse.class);
        var e2 = restTemplate.postForEntity("/api/v1/edge/events",
                new HttpEntity<>(new EdgeEventRequest(cam1.getId(), "ZONE_INTRUSION", "Zone A", 0.9, Instant.now(), Map.of("x", 0.1, "y", 0.1, "w", 0.2, "h", 0.4), "s3://ev.jpg"), evHeaders),
                EdgeEventResponse.class);
        assertThat(e1.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(e2.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(e2.getBody().duplicate()).isTrue();
        assertThat(e2.getBody().incidentId()).isEqualTo(e1.getBody().incidentId());

        // Site filter returns incident for site1 and empty for site2
        var s1Inc = restTemplate.exchange("/api/v1/incidents?siteId=" + site1.getId(), HttpMethod.GET, bearer(null, jwt), IncidentResponse[].class);
        var s2Inc = restTemplate.exchange("/api/v1/incidents?siteId=" + site2.getId(), HttpMethod.GET, bearer(null, jwt), IncidentResponse[].class);
        assertThat(s1Inc.getBody()).hasSize(1);
        assertThat(s2Inc.getBody()).isEmpty();
    }

    private Site saveSite(UUID tenantId, String name) {
        Site s = new Site();
        s.setTenantId(tenantId);
        s.setName(name);
        s.setStatus("ACTIVE");
        return siteRepository.save(s);
    }

    private <T> HttpEntity<T> bearer(T body, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return new HttpEntity<>(body, h);
    }

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder().requestFactory(JdkClientHttpRequestFactory.class);
        }
    }
}
