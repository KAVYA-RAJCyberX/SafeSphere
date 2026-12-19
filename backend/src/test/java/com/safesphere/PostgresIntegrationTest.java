package com.safesphere;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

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
class PostgresIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.6-alpine");

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsHealthAndSwaggerUi() {
        ResponseEntity<String> health = restTemplate.getForEntity("/api/v1/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("\"status\":\"UP\"");

        ResponseEntity<String> apiDocs = restTemplate.getForEntity("/v3/api-docs", String.class);
        assertThat(apiDocs.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(apiDocs.getBody()).contains("SafeSphere AI API");
    }

    @Test
    void flywayMigrationsCreateAllExpectedTablesAndRoles() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );

        assertThat(tables).contains(
                "tenants",
                "roles",
                "users",
                "sites",
                "edge_devices",
                "cameras",
                "camera_zones",
                "licences",
                "detection_events",
                "incidents",
                "audit_logs",
                "refresh_tokens",
                "subscription_plans",
                "tenant_subscriptions",
                "remote_commands"
        );

        List<String> roles = jdbcTemplate.queryForList("SELECT name FROM roles", String.class);
        assertThat(roles).containsExactlyInAnyOrder(
                "PLATFORM_ADMIN",
                "PLATFORM_SUPPORT",
                "TENANT_ADMIN",
                "SITE_MANAGER",
                "SAFETY_OFFICER",
                "VIEWER"
        );
    }
}
