package com.safesphere;

import com.safesphere.audit.AuditLogRepository;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.RegisterFirstAdminRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.auth.dto.UserProfileResponse;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.EdgeDeviceController;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.cameras.dto.CameraResponse;
import com.safesphere.cameras.dto.CreateCameraRequest;
import com.safesphere.incidents.DetectionEventRepository;
import com.safesphere.incidents.EdgeEventController;
import com.safesphere.incidents.IncidentRepository;
import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.licensing.LicenceModule;
import com.safesphere.licensing.LicenceRepository;
import com.safesphere.licensing.dto.CreateLicenceRequest;
import com.safesphere.licensing.dto.LicenceResponse;
import com.safesphere.sites.SiteRepository;
import com.safesphere.sites.dto.CreateSiteRequest;
import com.safesphere.sites.dto.SiteResponse;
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
import java.util.Map;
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
class Phase2EndToEndFlowIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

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
    private PasswordEncoder passwordEncoder;

    @Test
    void swaggerExposesAllPhase2EndpointsAndFullApiChainWorks() {
        // 1. Verify OpenAPI spec lists all Phase 2 endpoints
        ResponseEntity<String> openApiResp = restTemplate.getForEntity("/v3/api-docs", String.class);
        assertThat(openApiResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String docs = openApiResp.getBody();
        assertThat(docs).contains(
                "/api/v1/auth/login",
                "/api/v1/tenants",
                "/api/v1/sites",
                "/api/v1/cameras",
                "/api/v1/edge-devices",
                "/api/v1/licences",
                "/api/v1/licences/validate",
                "/api/v1/edge/events",
                "/api/v1/incidents",
                "/api/v1/incidents/stream",
                "/api/v1/analytics/summary",
                "/api/v1/analytics/reports/incidents.csv",
                "/api/v1/analytics/reports/incidents.pdf"
        );

        // Bootstrap platform admin for the API chain
        Tenant rootTenant = new Tenant();
        rootTenant.setName("SafeSphere Platform");
        rootTenant.setSlug("platform-" + UUID.randomUUID().toString().substring(0, 8));
        rootTenant.setStatus("ACTIVE");
        rootTenant = tenantRepository.save(rootTenant);

        User platformAdmin = new User();
        platformAdmin.setTenantId(rootTenant.getId());
        platformAdmin.setEmail("root-" + UUID.randomUUID().toString().substring(0, 8) + "@safesphere.test");
        platformAdmin.setPasswordHash(passwordEncoder.encode(PASSWORD));
        platformAdmin.setRole(Role.PLATFORM_ADMIN);
        platformAdmin.setStatus("ACTIVE");
        userRepository.save(platformAdmin);

        String platToken = login(platformAdmin.getEmail(), rootTenant.getSlug());

        // 2. Create TENANT + TENANT_ADMIN via API
        String tenantSlug = "acme-india-" + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<UserProfileResponse> adminResp = restTemplate.exchange(
                "/api/v1/auth/register-first-admin",
                HttpMethod.POST,
                bearer(new RegisterFirstAdminRequest("Acme India Pvt Ltd", tenantSlug, "admin@acme.test", PASSWORD), platToken),
                UserProfileResponse.class
        );
        assertThat(adminResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID tenantId = adminResp.getBody().tenantId();

        String tenantToken = login("admin@acme.test", tenantSlug);

        // 3. Create SITE via API
        ResponseEntity<SiteResponse> siteResp = restTemplate.exchange(
                "/api/v1/sites",
                HttpMethod.POST,
                bearer(new CreateSiteRequest("Pune Plant", "Pune, MH", "Asia/Kolkata"), tenantToken),
                SiteResponse.class
        );
        assertThat(siteResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID siteId = siteResp.getBody().id();

        // 4. Create CAMERA via API
        ResponseEntity<CameraResponse> camResp = restTemplate.exchange(
                "/api/v1/cameras",
                HttpMethod.POST,
                bearer(new CreateCameraRequest(siteId, "Main Gate Cam", "enc://rtsp/main-gate", "Gate 1"), tenantToken),
                CameraResponse.class
        );
        assertThat(camResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID cameraId = camResp.getBody().id();

        // 5. Register EDGE DEVICE via API
        ResponseEntity<EdgeDeviceController.RegisterEdgeDeviceResponse> edgeResp = restTemplate.exchange(
                "/api/v1/edge-devices",
                HttpMethod.POST,
                bearer(new EdgeDeviceController.RegisterEdgeDeviceRequest(siteId, "Edge Box 01", "1.0.0"), tenantToken),
                EdgeDeviceController.RegisterEdgeDeviceResponse.class
        );
        assertThat(edgeResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String deviceToken = edgeResp.getBody().deviceToken();
        assertThat(deviceToken).isNotBlank();

        // 6. Create LICENCE via API (platform admin)
        LocalDate today = LocalDate.now();
        ResponseEntity<LicenceResponse> licenceResp = restTemplate.exchange(
                "/api/v1/licences",
                HttpMethod.POST,
                bearer(new CreateLicenceRequest(tenantId, siteId, 50, Set.of(LicenceModule.PPE, LicenceModule.ZONE), today, today.plusDays(365)), platToken),
                LicenceResponse.class
        );
        assertThat(licenceResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(licenceResp.getBody().maxCameras()).isEqualTo(50);

        // 7. Ingest EDGE EVENT -> auto-creates INCIDENT via API
        HttpHeaders edgeHeaders = new HttpHeaders();
        edgeHeaders.set(EdgeEventController.EDGE_TOKEN_HEADER, deviceToken);
        EdgeEventRequest eventReq = new EdgeEventRequest(
                cameraId,
                "PPE",
                "Gate 1",
                0.92,
                Instant.now(),
                Map.of("x", 10.0, "y", 20.0, "w", 100.0, "h", 100.0),
                "s3://evidence/pune/gate1.jpg"
        );
        ResponseEntity<EdgeEventResponse> eventResp = restTemplate.postForEntity(
                "/api/v1/edge/events",
                new HttpEntity<>(eventReq, edgeHeaders),
                EdgeEventResponse.class
        );
        assertThat(eventResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID incidentId = eventResp.getBody().incidentId();

        // 8. Verify INCIDENT is readable via API
        ResponseEntity<IncidentResponse> incidentResp = restTemplate.exchange(
                "/api/v1/incidents/" + incidentId,
                HttpMethod.GET,
                bearer(null, tenantToken),
                IncidentResponse.class
        );
        assertThat(incidentResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(incidentResp.getBody().tenantId()).isEqualTo(tenantId);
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

    private <T> HttpEntity<T> bearer(T body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder().requestFactory(JdkClientHttpRequestFactory.class);
        }
    }
}
