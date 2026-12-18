package com.safesphere;

import com.safesphere.analytics.dto.AnalyticsSummaryResponse;
import com.safesphere.analytics.dto.TimeSeriesPoint;
import com.safesphere.audit.AuditLogRepository;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.incidents.DetectionEvent;
import com.safesphere.incidents.DetectionEventRepository;
import com.safesphere.incidents.Incident;
import com.safesphere.incidents.IncidentRepository;
import com.safesphere.incidents.IncidentStatus;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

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
class AnalyticsIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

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
    private DetectionEventRepository detectionEventRepository;
    @Autowired
    private IncidentRepository incidentRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Tenant tenantA;
    private Tenant tenantB;
    private User userA;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        incidentRepository.deleteAll();
        detectionEventRepository.deleteAll();
        cameraRepository.deleteAll();
        siteRepository.deleteAll();
        userRepository.deleteAll();
        tenantRepository.deleteAll();

        tenantA = createTenant("Alpha Industries", "alpha-" + shortId());
        tenantB = createTenant("Beta Corp", "beta-" + shortId());
        userA = createUser(tenantA.getId(), "analyst@alpha.test", Role.SAFETY_OFFICER);

        Site siteA = createSite(tenantA.getId(), "Plant Alpha");
        Camera camA = createCamera(tenantA.getId(), siteA.getId(), "Cam A1");

        Site siteB = createSite(tenantB.getId(), "Plant Beta");
        Camera camB = createCamera(tenantB.getId(), siteB.getId(), "Cam B1");

        Instant now = Instant.now();
        // Tenant A: 2 incidents in Loading Bay (1 ACKNOWLEDGED in ~60s, 1 FALSE_POSITIVE)
        createIncident(tenantA.getId(), camA.getId(), "PPE", "Loading Bay", now.minus(1, ChronoUnit.DAYS),
                IncidentStatus.ACKNOWLEDGED, now.plusSeconds(60), null);
        createIncident(tenantA.getId(), camA.getId(), "ZONE", "Loading Bay", now,
                IncidentStatus.FALSE_POSITIVE, null, "shadow");

        // Tenant B: 1 incident (must never appear in Tenant A analytics or exports)
        createIncident(tenantB.getId(), camB.getId(), "FIRE_SMOKE", "Secret Zone", now,
                IncidentStatus.OPEN, null, null);
    }

    @Test
    void summaryAndTimeSeriesAreTenantScopedAndAccurate() {
        String token = loginAs(userA, tenantA.getSlug());

        ResponseEntity<AnalyticsSummaryResponse> summaryResp = restTemplate.exchange(
                "/api/v1/analytics/summary?topZonesLimit=5",
                HttpMethod.GET,
                bearer(token),
                AnalyticsSummaryResponse.class
        );
        assertThat(summaryResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        AnalyticsSummaryResponse s = summaryResp.getBody();
        assertThat(s.totalIncidents()).isEqualTo(2);
        assertThat(s.falsePositiveRate()).isCloseTo(0.5, within(0.001));
        assertThat(s.averageAcknowledgeSeconds()).isGreaterThan(0.0);
        assertThat(s.byType()).hasSize(2);
        assertThat(s.bySite()).hasSize(1);
        assertThat(s.bySite().get(0).label()).isEqualTo("Plant Alpha");
        assertThat(s.byCamera()).hasSize(1);
        assertThat(s.byCamera().get(0).label()).isEqualTo("Cam A1");
        assertThat(s.topRepeatingZones()).hasSize(1);
        assertThat(s.topRepeatingZones().get(0).label()).isEqualTo("Loading Bay");
        assertThat(s.topRepeatingZones().get(0).count()).isEqualTo(2);

        ResponseEntity<TimeSeriesPoint[]> dayResp = restTemplate.exchange(
                "/api/v1/analytics/incidents/timeseries?bucket=day",
                HttpMethod.GET,
                bearer(token),
                TimeSeriesPoint[].class
        );
        assertThat(dayResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(dayResp.getBody()).hasSize(2);

        ResponseEntity<TimeSeriesPoint[]> weekResp = restTemplate.exchange(
                "/api/v1/analytics/incidents/timeseries?bucket=week",
                HttpMethod.GET,
                bearer(token),
                TimeSeriesPoint[].class
        );
        assertThat(weekResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(weekResp.getBody()).isNotEmpty();
    }

    @Test
    void csvAndPdfExportsContainOnlyTenantAData() {
        String token = loginAs(userA, tenantA.getSlug());

        ResponseEntity<byte[]> csvResp = restTemplate.exchange(
                "/api/v1/analytics/reports/incidents.csv",
                HttpMethod.GET,
                bearer(token),
                byte[].class
        );
        assertThat(csvResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String csv = new String(csvResp.getBody(), StandardCharsets.UTF_8);
        assertThat(csv).contains("incident_id,status,type,site,camera,zone");
        assertThat(csv).contains("Plant Alpha");
        assertThat(csv).contains("Loading Bay");
        assertThat(csv).doesNotContain("Plant Beta");
        assertThat(csv).doesNotContain("Secret Zone");

        ResponseEntity<byte[]> pdfResp = restTemplate.exchange(
                "/api/v1/analytics/reports/incidents.pdf",
                HttpMethod.GET,
                bearer(token),
                byte[].class
        );
        assertThat(pdfResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String pdf = new String(pdfResp.getBody(), StandardCharsets.US_ASCII);
        assertThat(pdf).startsWith("%PDF-1.4");
        assertThat(pdf).contains("Plant Alpha");
        assertThat(pdf).doesNotContain("Plant Beta");
    }

    private void createIncident(
            UUID tenantId,
            UUID cameraId,
            String type,
            String zoneName,
            Instant eventTs,
            IncidentStatus status,
            Instant acknowledgedAt,
            String fpReason
    ) {
        DetectionEvent ev = new DetectionEvent();
        ev.setTenantId(tenantId);
        ev.setCameraId(cameraId);
        ev.setType(type);
        ev.setZoneName(zoneName);
        ev.setConfidence(0.9);
        ev.setEventTimestamp(eventTs);
        ev.setBbox(Map.of("x", 0.0, "y", 0.0, "w", 10.0, "h", 10.0));
        ev = detectionEventRepository.save(ev);

        Incident inc = new Incident();
        inc.setTenantId(tenantId);
        inc.setEventId(ev.getId());
        inc.setStatus(status);
        inc.setAcknowledgedAt(acknowledgedAt);
        inc.setFalsePositiveReason(fpReason);
        incidentRepository.save(inc);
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
        c.setRtspUrlEncrypted("enc://rtsp");
        c.setStatus("ACTIVE");
        return cameraRepository.save(c);
    }

    private User createUser(UUID tenantId, String email, Role role) {
        User u = new User();
        u.setTenantId(tenantId);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setRole(role);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private String loginAs(User user, String slug) {
        ResponseEntity<TokenResponse> resp = restTemplate.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest(user.getEmail(), PASSWORD, slug),
                TokenResponse.class
        );
        return resp.getBody().accessToken();
    }

    private HttpEntity<Void> bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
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
