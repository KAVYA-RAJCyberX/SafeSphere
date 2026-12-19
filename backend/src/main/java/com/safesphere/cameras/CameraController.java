package com.safesphere.cameras;

import com.safesphere.cameras.dto.CameraResponse;
import com.safesphere.cameras.dto.CreateCameraRequest;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.common.security.RtspEncryptionService;
import com.safesphere.common.tenant.TenantContext;
import com.safesphere.licensing.LicenceRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cameras")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Cameras", description = "Tenant-scoped camera management endpoints")
public class CameraController {

    private final CameraRepository cameraRepository;
    private final CameraZoneRepository cameraZoneRepository;
    private final RtspEncryptionService rtspEncryptionService;
    private final LicenceRepository licenceRepository;

    @org.springframework.beans.factory.annotation.Value("${safesphere.mediamtx.hls-base-url:http://localhost:8888}")
    private String mediamtxHlsBaseUrl;

    @org.springframework.beans.factory.annotation.Value("${safesphere.mediamtx.webrtc-base-url:http://localhost:8889}")
    private String mediamtxWebrtcBaseUrl;

    public record CameraPlaybackResponse(
            UUID cameraId,
            String streamKey,
            String hlsUrl,
            String webrtcUrl,
            String protocol,
            String advisoryNote
    ) {
    }

    public record CreateZoneRequest(
            @jakarta.validation.constraints.NotBlank String name,
            @jakarta.validation.constraints.NotNull CameraZoneRuleType ruleType,
            @jakarta.validation.constraints.Size(min = 3) @Valid List<PolygonPoint> polygonPoints
    ) {
    }

    public record ZoneResponse(
            UUID id,
            UUID cameraId,
            String name,
            CameraZoneRuleType ruleType,
            List<PolygonPoint> polygonPoints
    ) {
    }

    @GetMapping("/{cameraId}/zones")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "List detection zones for a camera in the current tenant")
    public ResponseEntity<List<ZoneResponse>> listZones(@PathVariable UUID cameraId) {
        UUID tenantId = TenantContext.requireTenantId();
        cameraRepository.findByIdAndTenantId(cameraId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
        List<ZoneResponse> zones = cameraZoneRepository
                .findAllByCameraIdAndTenantIdOrderByCreatedAtAsc(cameraId, tenantId).stream()
                .map(z -> new ZoneResponse(z.getId(), z.getCameraId(), z.getName(), z.getRuleType(), z.getPolygonPoints()))
                .toList();
        return ResponseEntity.ok(zones);
    }

    @PostMapping("/{cameraId}/zones")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER')")
    @Operation(summary = "Save a polygon detection zone for a camera")
    public ResponseEntity<ZoneResponse> createZone(
            @PathVariable UUID cameraId,
            @Valid @RequestBody CreateZoneRequest request
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        cameraRepository.findByIdAndTenantId(cameraId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
        CameraZone zone = new CameraZone();
        zone.setTenantId(tenantId);
        zone.setCameraId(cameraId);
        zone.setName(request.name().trim());
        zone.setRuleType(request.ruleType());
        zone.setPolygonPoints(request.polygonPoints());
        zone = cameraZoneRepository.save(zone);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ZoneResponse(zone.getId(), zone.getCameraId(), zone.getName(), zone.getRuleType(), zone.getPolygonPoints()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "List cameras in the current tenant")
    public ResponseEntity<List<CameraResponse>> listCameras() {
        UUID tenantId = TenantContext.requireTenantId();
        List<CameraResponse> cameras = cameraRepository.findAllByTenantId(tenantId).stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(cameras);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get a camera by ID within the current tenant")
    public ResponseEntity<CameraResponse> getCamera(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Camera camera = cameraRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
        return ResponseEntity.ok(toResponse(camera));
    }

    @GetMapping("/{id}/playback")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get browser-safe MediaMTX HLS/WebRTC relay URLs (never returns RTSP credentials)")
    public ResponseEntity<CameraPlaybackResponse> getPlayback(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Camera camera = cameraRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found"));
        String streamKey = "cam-" + camera.getId();
        String hlsBase = mediamtxHlsBaseUrl.endsWith("/")
                ? mediamtxHlsBaseUrl.substring(0, mediamtxHlsBaseUrl.length() - 1)
                : mediamtxHlsBaseUrl;
        String webrtcBase = mediamtxWebrtcBaseUrl.endsWith("/")
                ? mediamtxWebrtcBaseUrl.substring(0, mediamtxWebrtcBaseUrl.length() - 1)
                : mediamtxWebrtcBaseUrl;
        return ResponseEntity.ok(new CameraPlaybackResponse(
                camera.getId(),
                streamKey,
                hlsBase + "/" + streamKey + "/index.m3u8",
                webrtcBase + "/" + streamKey,
                "HLS_AND_WEBRTC_VIA_MEDIAMTX",
                "Relay URL only. Raw RTSP URLs and camera credentials are never sent to the browser."
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER')")
    @Operation(summary = "Create a camera in the current tenant")
    public ResponseEntity<CameraResponse> createCamera(@Valid @RequestBody CreateCameraRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        int maxAllowed = licenceRepository.sumActiveMaxCameras(tenantId, java.time.LocalDate.now());
        if (maxAllowed > 0) {
            long activeCount = cameraRepository.countByTenantIdAndStatusNot(tenantId, "DELETED");
            if (activeCount >= maxAllowed) {
                throw new ConflictException(
                        "Licence camera limit reached (" + activeCount + "/" + maxAllowed + ")"
                );
            }
        }
        Camera camera = new Camera();
        camera.setTenantId(tenantId);
        camera.setSiteId(request.siteId());
        camera.setName(request.name().trim());
        camera.setRtspUrlEncrypted(rtspEncryptionService.encrypt(request.rtspUrlEncrypted()));
        camera.setZoneName(request.zoneName());
        camera.setStatus("ACTIVE");
        Camera saved = cameraRepository.save(camera);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(saved));
    }

    private CameraResponse toResponse(Camera camera) {
        return new CameraResponse(
                camera.getId(),
                camera.getTenantId(),
                camera.getSiteId(),
                camera.getName(),
                camera.getZoneName(),
                camera.getStatus()
        );
    }
}
