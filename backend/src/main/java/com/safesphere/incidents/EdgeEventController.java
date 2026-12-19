package com.safesphere.incidents;

import com.safesphere.auth.JwtService;
import com.safesphere.cameras.Camera;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.CameraZone;
import com.safesphere.cameras.CameraZoneRepository;
import com.safesphere.cameras.CameraZoneRuleType;
import com.safesphere.cameras.EdgeDevice;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.cameras.PolygonPoint;
import com.safesphere.common.storage.MinioPresignService;
import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/edge")
@RequiredArgsConstructor
@Tag(name = "Edge Ingestion", description = "Outbound event ingestion, heartbeat, and config sync for edge agents")
public class EdgeEventController {

    public static final String EDGE_TOKEN_HEADER = "X-Edge-Device-Token";
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final EdgeEventIngestionService ingestionService;
    private final EdgeDeviceRepository edgeDeviceRepository;
    private final CameraRepository cameraRepository;
    private final CameraZoneRepository cameraZoneRepository;
    private final JwtService jwtService;
    private final MinioPresignService minioPresignService;

    public record EdgeEvidenceUploadRequest(
            @jakarta.validation.constraints.NotNull UUID cameraId,
            @jakarta.validation.constraints.NotBlank String filename
    ) {
    }

    public record EdgeHeartbeatRequest(
            String softwareVersion,
            Double cpuPercent,
            Double ramPercent,
            Double diskPercent,
            Double gpuPercent
    ) {
    }

    public record EdgeHeartbeatResponse(
            UUID deviceId,
            UUID tenantId,
            UUID siteId,
            String status,
            Instant serverTime
    ) {
    }

    public record EdgeZoneConfig(
            UUID id,
            String name,
            CameraZoneRuleType ruleType,
            List<PolygonPoint> polygonPoints
    ) {
    }

    public record EdgeCameraConfig(
            UUID id,
            UUID siteId,
            String name,
            String zoneName,
            String status,
            List<EdgeZoneConfig> zones
    ) {
    }

    public record EdgeConfigResponse(
            UUID deviceId,
            UUID tenantId,
            UUID siteId,
            List<EdgeCameraConfig> cameras
    ) {
    }

    @PostMapping("/events")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Ingest a detection event from an authenticated edge device")
    public ResponseEntity<EdgeEventResponse> ingestEvent(
            @RequestHeader(value = EDGE_TOKEN_HEADER, required = false) String deviceToken,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody EdgeEventRequest request,
            HttpServletRequest httpRequest
    ) {
        EdgeEventResponse response = ingestionService.ingest(
                deviceToken,
                request,
                idempotencyKey,
                httpRequest.getRemoteAddr()
        );
        HttpStatus status = response.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @PostMapping("/heartbeat")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Record edge device heartbeat and telemetry")
    public ResponseEntity<EdgeHeartbeatResponse> heartbeat(
            @RequestHeader(value = EDGE_TOKEN_HEADER, required = false) String deviceToken,
            @RequestBody(required = false) EdgeHeartbeatRequest request
    ) {
        EdgeDevice device = authenticateEdgeDevice(deviceToken);
        device.setLastHeartbeat(Instant.now());
        device.setStatus("ONLINE");
        if (request != null && request.softwareVersion() != null && !request.softwareVersion().isBlank()) {
            device.setVersion(request.softwareVersion().trim());
        }
        device = edgeDeviceRepository.save(device);
        return ResponseEntity.ok(new EdgeHeartbeatResponse(
                device.getId(),
                device.getTenantId(),
                device.getSiteId(),
                device.getStatus(),
                Instant.now()
        ));
    }

    @GetMapping("/config")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Pull tenant-safe camera and zone configuration for this edge device's site")
    public ResponseEntity<EdgeConfigResponse> getConfig(
            @RequestHeader(value = EDGE_TOKEN_HEADER, required = false) String deviceToken
    ) {
        EdgeDevice device = authenticateEdgeDevice(deviceToken);
        UUID tenantId = device.getTenantId();
        UUID siteId = device.getSiteId();

        List<Camera> cameras = cameraRepository.findAllByTenantIdAndSiteIdAndStatusNot(tenantId, siteId, "DELETED");
        List<EdgeCameraConfig> camConfigs = cameras.stream().map(cam -> {
            List<CameraZone> zones = cameraZoneRepository
                    .findAllByCameraIdAndTenantIdOrderByCreatedAtAsc(cam.getId(), tenantId);
            List<EdgeZoneConfig> zoneConfigs = zones.stream()
                    .map(z -> new EdgeZoneConfig(z.getId(), z.getName(), z.getRuleType(), z.getPolygonPoints()))
                    .toList();
            // Never expose raw or encrypted camera credentials in config sync responses
            return new EdgeCameraConfig(cam.getId(), cam.getSiteId(), cam.getName(), cam.getZoneName(), cam.getStatus(), zoneConfigs);
        }).toList();

        return ResponseEntity.ok(new EdgeConfigResponse(device.getId(), tenantId, siteId, camConfigs));
    }

    @PostMapping("/evidence/upload-url")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Issue a tenant-scoped pre-signed MinIO upload URL for an authenticated edge device")
    public ResponseEntity<MinioPresignService.PresignedUrlResult> createEvidenceUploadUrl(
            @RequestHeader(value = EDGE_TOKEN_HEADER, required = false) String deviceToken,
            @Valid @RequestBody EdgeEvidenceUploadRequest request
    ) {
        EdgeDevice device = authenticateEdgeDevice(deviceToken);
        String key = device.getTenantId() + "/" + request.cameraId() + "/" + request.filename().trim();
        return ResponseEntity.ok(minioPresignService.createPresignedPutUrl(device.getTenantId(), key));
    }

    private EdgeDevice authenticateEdgeDevice(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadCredentialsException("Missing edge device token");
        }
        String hash = jwtService.hashToken(rawToken.trim());
        return edgeDeviceRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadCredentialsException("Invalid edge device token"));
    }
}
