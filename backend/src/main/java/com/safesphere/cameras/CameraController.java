package com.safesphere.cameras;

import com.safesphere.cameras.dto.CameraResponse;
import com.safesphere.cameras.dto.CreateCameraRequest;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.common.tenant.TenantContext;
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

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER')")
    @Operation(summary = "Create a camera in the current tenant")
    public ResponseEntity<CameraResponse> createCamera(@Valid @RequestBody CreateCameraRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Camera camera = new Camera();
        camera.setTenantId(tenantId);
        camera.setSiteId(request.siteId());
        camera.setName(request.name().trim());
        camera.setRtspUrlEncrypted(request.rtspUrlEncrypted());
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
