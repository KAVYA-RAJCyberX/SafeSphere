package com.safesphere;

import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.auth.dto.LoginRequest;
import com.safesphere.auth.dto.TokenResponse;
import com.safesphere.subscriptions.RemoteCommandType;
import com.safesphere.subscriptions.dto.CreateSubscriptionRequest;
import com.safesphere.subscriptions.dto.IssueRemoteCommandRequest;
import com.safesphere.subscriptions.dto.PlatformTenantOverviewResponse;
import com.safesphere.subscriptions.dto.RemoteCommandResponse;
import com.safesphere.subscriptions.dto.SubscriptionResponse;
import com.safesphere.subscriptions.dto.VerifyApplyCommandRequest;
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

import java.time.LocalDate;
import java.util.Base64;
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
class Phase4SubscriptionIntegrationTest {

    private static final String PASSWORD = "SafeSphere@2026";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @TestConfiguration
    static class HttpClientConfig {
        @Bean
        RestTemplateBuilder restTemplateBuilder() {
            return new RestTemplateBuilder()
                    .requestFactory(() -> new JdkClientHttpRequestFactory());
        }
    }

    @Test
    void signedCommandsSuspendReactivatePreventReplayRejectTamperAndEnforceIsolation() {
        Tenant tenantA = createTenant("Factory A", "factory-a-" + UUID.randomUUID().toString().substring(0, 6));
        Tenant tenantB = createTenant("Factory B", "factory-b-" + UUID.randomUUID().toString().substring(0, 6));

        User owner = createUser(tenantA.getId(), "owner-" + UUID.randomUUID() + "@safesphere.local", Role.PLATFORM_ADMIN);
        User tenantBAdmin = createUser(tenantB.getId(), "adminb-" + UUID.randomUUID() + "@safesphere.local", Role.TENANT_ADMIN);

        String ownerToken = login(owner.getEmail(), tenantA.getSlug());
        String tenantBToken = login(tenantBAdmin.getEmail(), tenantB.getSlug());

        HttpHeaders ownerHeaders = bearer(ownerToken);
        HttpHeaders tenantBHeaders = bearer(tenantBToken);

        // 1. Create subscription for Tenant A
        CreateSubscriptionRequest createReq = new CreateSubscriptionRequest(
                tenantA.getId(),
                null,
                "install-factory-a-01",
                20,
                2,
                10,
                List.of("PPE", "ZONE"),
                LocalDate.now(),
                LocalDate.now().plusYears(1),
                7
        );
        ResponseEntity<SubscriptionResponse> subResp = restTemplate.exchange(
                "/api/v1/subscriptions",
                HttpMethod.POST,
                new HttpEntity<>(createReq, ownerHeaders),
                SubscriptionResponse.class
        );
        assertThat(subResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID subId = subResp.getBody().id();
        assertThat(subResp.getBody().state()).isEqualTo("ACTIVE");

        // 2. Issue signed SUSPEND command
        IssueRemoteCommandRequest suspendReq = new IssueRemoteCommandRequest(
                RemoteCommandType.SUSPEND, "Payment overdue", null, null, null, null, null, 30
        );
        ResponseEntity<RemoteCommandResponse> issuedSuspend = restTemplate.exchange(
                "/api/v1/subscriptions/" + subId + "/commands",
                HttpMethod.POST,
                new HttpEntity<>(suspendReq, ownerHeaders),
                RemoteCommandResponse.class
        );
        assertThat(issuedSuspend.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        RemoteCommandResponse cmd = issuedSuspend.getBody();
        assertThat(cmd.status()).isEqualTo("ISSUED");
        assertThat(cmd.algorithm()).isEqualTo("SHA256withRSA");

        // 3. Apply valid signed SUSPEND command
        VerifyApplyCommandRequest applyReq = new VerifyApplyCommandRequest(
                cmd.payloadBase64(), cmd.signatureBase64(), cmd.algorithm()
        );
        ResponseEntity<RemoteCommandResponse> applied = restTemplate.exchange(
                "/api/v1/subscriptions/commands/" + cmd.id() + "/verify-apply",
                HttpMethod.POST,
                new HttpEntity<>(applyReq, ownerHeaders),
                RemoteCommandResponse.class
        );
        assertThat(applied.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(applied.getBody().status()).isEqualTo("APPLIED");
        assertThat(applied.getBody().previousState()).isEqualTo("ACTIVE");
        assertThat(applied.getBody().newState()).isEqualTo("SUSPENDED");

        // 4. Replay of same command must be rejected with 409 CONFLICT
        ResponseEntity<String> replay = restTemplate.exchange(
                "/api/v1/subscriptions/commands/" + cmd.id() + "/verify-apply",
                HttpMethod.POST,
                new HttpEntity<>(applyReq, ownerHeaders),
                String.class
        );
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // 5. Tampered signature on a new REACTIVATE command must be rejected with 403 FORBIDDEN
        IssueRemoteCommandRequest reactivateReq = new IssueRemoteCommandRequest(
                RemoteCommandType.REACTIVATE, "Payment received", null, null, null, null, null, 30
        );
        RemoteCommandResponse cmd2 = restTemplate.exchange(
                "/api/v1/subscriptions/" + subId + "/commands",
                HttpMethod.POST,
                new HttpEntity<>(reactivateReq, ownerHeaders),
                RemoteCommandResponse.class
        ).getBody();

        String tamperedSig = Base64.getEncoder().encodeToString("tampered-signature".getBytes());
        VerifyApplyCommandRequest tamperedReq = new VerifyApplyCommandRequest(
                cmd2.payloadBase64(), tamperedSig, cmd2.algorithm()
        );
        ResponseEntity<String> tamperedResp = restTemplate.exchange(
                "/api/v1/subscriptions/commands/" + cmd2.id() + "/verify-apply",
                HttpMethod.POST,
                new HttpEntity<>(tamperedReq, ownerHeaders),
                String.class
        );
        assertThat(tamperedResp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 6. Platform overview accessible to PLATFORM_ADMIN, forbidden to TENANT_ADMIN
        ResponseEntity<PlatformTenantOverviewResponse[]> overviewOk = restTemplate.exchange(
                "/api/v1/subscriptions/overview",
                HttpMethod.GET,
                new HttpEntity<>(ownerHeaders),
                PlatformTenantOverviewResponse[].class
        );
        assertThat(overviewOk.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(overviewOk.getBody()).isNotEmpty();

        ResponseEntity<String> overviewForbidden = restTemplate.exchange(
                "/api/v1/subscriptions/overview",
                HttpMethod.GET,
                new HttpEntity<>(tenantBHeaders),
                String.class
        );
        assertThat(overviewForbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 7. Tenant B admin cannot issue a remote command on Tenant A's subscription
        ResponseEntity<String> crossTenantCmd = restTemplate.exchange(
                "/api/v1/subscriptions/" + subId + "/commands",
                HttpMethod.POST,
                new HttpEntity<>(reactivateReq, tenantBHeaders),
                String.class
        );
        assertThat(crossTenantCmd.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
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
