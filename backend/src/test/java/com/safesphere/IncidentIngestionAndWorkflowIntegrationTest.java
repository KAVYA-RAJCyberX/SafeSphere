package com.safesphere;

import com.safesphere.audit.AuditLogRepository;
import com.safesphere.auth.JwtService;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.EdgeDevice;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.incidents.DetectionEventRepository;
import com.safesphere.incidents.EdgeEventController;
import com.safesphere.incidents.Incident;
import com.safesphere.incidents.IncidentRepository;
import com.safesphere.incidents.IncidentService;
import com.safesphere.incidents.IncidentStatus;
import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.incidents.dto.UpdateIncidentStatusRequest;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class IncidentIngestionAndWorkflowIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";
    private static final String EDGE_TOKEN = "edge-device-secret-token-for-testing";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private SiteRepository siteRepository;
    @Autowired
    private CameraRepository cameraRepository;
    @Autowired
    private EdgeDeviceRepository edgeDeviceRepository;
    @Autowired
    private DetectionEventRepository detectionEventRepository;
    @Autowired
    private IncidentRepository incidentRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private IncidentService incidentService;

    private Tenant tenant;
    private Site site;
    private Camera camera;
    private User safetyOfficer;
    private User siteManager;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        incidentRepository.deleteAll();
        detectionEventRepository.deleteAll();
        edgeDeviceRepository.deleteAll();
        cameraRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        tenantRepository.deleteAll();

        tenant = new Tenant();
        tenant.setName("Incident Test Factory");
        tenant.setSlug("incident-factory-" + UUID.randomUUID().toString().substring(0, 8));
        tenant.setStatus("ACTIVE");
        tenant = tenantRepository.save(tenant);

        site = new Site();
        site.setTenantId(tenant.getId());
        site.setName("Assembly Line 1");
        site.setStatus("ACTIVE");
        site = siteRepository.save(site);

        camera = new Camera();
        camera.setTenantId(tenant.getId());
        camera.setSiteId(site.getId());
        camera.setName("Bay 1 Cam");
        camera.setRtspUrlEncrypted("enc://rtsp/bay1");
        camera.setStatus("ACTIVE");
        camera = cameraRepository.save(camera);

        EdgeDevice edge = new EdgeDevice();
        edge.setTenantId(tenant.getId());
        edge.setSiteId(site.getId());
        edge.setName("Edge Server 01");
        edge.setTokenHash(jwtService.hashToken(EDGE_TOKEN));
        edge.setStatus("OFFLINE");
        edgeDeviceRepository.save(edge);

        safetyOfficer = createUser("officer@inc.test", Role.SAFETY_OFFICER);
        siteManager = createUser("manager@inc.test", Role.SITE_MANAGER);
    }

    @Test
    void duplicateEventsWithinSixtySecondsBecomeOneIncident() {
        Instant t0 = Instant.now().minusSeconds(10);
        EdgeEventRequest firstReq = new EdgeEventRequest(
                camera.getId(),
                "NO_HELMET",
                "Loading Bay",
                0.91,
                t0,
                Map.of("x", 10.0, "y", 20.0, "w", 100.0, "h", 120.0),
                "s3://evidence/snap-1.jpg"
        );

        // Missing token rejected
        ResponseEntity<String> noToken = restTemplate.postForEntity("/api/v1/edge/events", firstReq, String.class);
        assertThat(noToken.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // First event creates incident
        ResponseEntity<EdgeEventResponse> firstResp = postEdgeEvent(firstReq);
        assertThat(firstResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(firstResp.getBody().duplicate()).isFalse();
        assertThat(firstResp.getBody().incidentStatus()).isEqualTo(IncidentStatus.OPEN);
        UUID firstIncidentId = firstResp.getBody().incidentId();

        // Duplicate 30s later -> suppressed, returns same incident ID
        EdgeEventRequest dupReq = new EdgeEventRequest(
                camera.getId(), "NO_HELMET", "Loading Bay", 0.88,
                t0.plusSeconds(30), firstReq.bbox(), "s3://evidence/snap-2.jpg"
        );
        ResponseEntity<EdgeEventResponse> dupResp = postEdgeEvent(dupReq);
        assertThat(dupResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(dupResp.getBody().duplicate()).isTrue();
        assertThat(dupResp.getBody().incidentId()).isEqualTo(firstIncidentId);

        // Different zone within 60s -> creates new incident
        EdgeEventRequest otherZoneReq = new EdgeEventRequest(
                camera.getId(), "NO_HELMET", "Welding Area", 0.90,
                t0.plusSeconds(35), firstReq.bbox(), "s3://evidence/snap-3.jpg"
        );
        ResponseEntity<EdgeEventResponse> otherZoneResp = postEdgeEvent(otherZoneReq);
        assertThat(otherZoneResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(otherZoneResp.getBody().incidentId()).isNotEqualTo(firstIncidentId);

        assertThat(incidentRepository.count()).isEqualTo(2);
    }

    @Test
    void validStatusTransitionsAndFalsePositiveFeedback() {
        String token = loginAs(safetyOfficer);

        UUID inc1 = postEdgeEvent(new EdgeEventRequest(
                camera.getId(), "FIRE_SMOKE", "Boiler Room", 0.95,
                Instant.now(), Map.of("x", 0.0, "y", 0.0, "w", 50.0, "h", 50.0), "s3://ev/fire.jpg"
        )).getBody().incidentId();

        // OPEN -> ACKNOWLEDGED
        ResponseEntity<IncidentResponse> ack = patchStatus(inc1, token, new UpdateIncidentStatusRequest(
                IncidentStatus.ACKNOWLEDGED, safetyOfficer.getId(), "Checking boiler room", null
        ));
        assertThat(ack.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ack.getBody().status()).isEqualTo(IncidentStatus.ACKNOWLEDGED);
        assertThat(ack.getBody().acknowledgedAt()).isNotNull();
        assertThat(ack.getBody().assignedTo()).isEqualTo(safetyOfficer.getId());

        // ACKNOWLEDGED -> RESOLVED
        ResponseEntity<IncidentResponse> res = patchStatus(inc1, token, new UpdateIncidentStatusRequest(
                IncidentStatus.RESOLVED, safetyOfficer.getId(), "Steam leak cleared", null
        ));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().status()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(res.getBody().resolvedAt()).isNotNull();

        // OPEN -> FALSE_POSITIVE stores feedback
        UUID inc2 = postEdgeEvent(new EdgeEventRequest(
                camera.getId(), "RESTRICTED_AREA", "Gate 2", 0.72,
                Instant.now().plusSeconds(1), Map.of("x", 5.0, "y", 5.0, "w", 40.0, "h", 40.0), "s3://ev/fp.jpg"
        )).getBody().incidentId();

        ResponseEntity<IncidentResponse> fp = patchStatus(inc2, token, new UpdateIncidentStatusRequest(
                IncidentStatus.FALSE_POSITIVE, safetyOfficer.getId(), "Shadow on floor", "lighting_shadow"
        ));
        assertThat(fp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(fp.getBody().status()).isEqualTo(IncidentStatus.FALSE_POSITIVE);
        assertThat(fp.getBody().falsePositiveReason()).isEqualTo("lighting_shadow");
    }

    @Test
    void invalidStatusTransitionsAreRejectedWithConflict() {
        String token = loginAs(safetyOfficer);

        UUID incId = postEdgeEvent(new EdgeEventRequest(
                camera.getId(), "VEHICLE", "Dock 1", 0.85,
                Instant.now(), Map.of("x", 1.0, "y", 2.0, "w", 80.0, "h", 60.0), "s3://ev/veh.jpg"
        )).getBody().incidentId();

        // OPEN -> RESOLVED directly is invalid
        ResponseEntity<String> skipAck = patchStatusRaw(incId, token, new UpdateIncidentStatusRequest(
                IncidentStatus.RESOLVED, null, "Skipping ack", null
        ));
        assertThat(skipAck.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // OPEN -> FALSE_POSITIVE is valid, then FALSE_POSITIVE -> OPEN is invalid
        patchStatus(incId, token, new UpdateIncidentStatusRequest(
                IncidentStatus.FALSE_POSITIVE, null, "Test alert", "test"
        ));
        ResponseEntity<String> reopen = patchStatusRaw(incId, token, new UpdateIncidentStatusRequest(
                IncidentStatus.OPEN, null, "Reopen", null
        ));
        assertThat(reopen.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void escalationFlagsOverdueUnacknowledgedIncident() {
        UUID incId = postEdgeEvent(new EdgeEventRequest(
                camera.getId(), "FIRE_SMOKE", "Storage", 0.93,
                Instant.now().minus(20, ChronoUnit.MINUTES),
                Map.of("x", 1.0, "y", 1.0, "w", 50.0, "h", 50.0),
                "s3://ev/smoke.jpg"
        )).getBody().incidentId();

        int escalated = incidentService.escalateUnacknowledgedIncidents(Instant.now().plus(20, ChronoUnit.MINUTES));
        assertThat(escalated).isEqualTo(1);

        Incident saved = incidentRepository.findById(incId).orElseThrow();
        assertThat(saved.getEscalatedAt()).isNotNull();
        assertThat(auditLogRepository.findAllByTenantIdAndAction(tenant.getId(), "INCIDENT_ESCALATED")).hasSize(1);
    }

    private ResponseEntity<EdgeEventResponse> postEdgeEvent(EdgeEventRequest req) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(EdgeEventController.EDGE_TOKEN_HEADER, EDGE_TOKEN);
        return restTemplate.postForEntity("/api/v1/edge/events", new HttpEntity<>(req, headers), EdgeEventResponse.class);
    }

    private ResponseEntity<IncidentResponse> patchStatus(UUID id, String token, UpdateIncidentStatusRequest req) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange("/api/v1/incidents/" + id + "/status", HttpMethod.PATCH, new HttpEntity<>(req, headers), IncidentResponse.class);
    }

    private ResponseEntity<String> patchStatusRaw(UUID id, String token, UpdateIncidentStatusRequest req) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange("/api/v1/incidents/" + id + "/status", HttpMethod.PATCH, new HttpEntity<>(req, headers), String.class);
    }

    private String loginAs(User user) {
        ResponseEntity<TokenResponse> resp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(user.getEmail(), PASSWORD, tenant.getSlug()),
                TokenResponse.class
        );
        return resp.getBody().accessToken();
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
