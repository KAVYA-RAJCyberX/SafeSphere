package com.safesphere.cameras;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.auth.JwtService;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.common.tenant.TenantContext;
import com.safesphere.sites.SiteRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/edge-devices")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Edge Devices", description = "Register site edge agents and issue outbound ingestion tokens")
public class EdgeDeviceController {

    private final EdgeDeviceRepository edgeDeviceRepository;
    private final SiteRepository siteRepository;
    private final JwtService jwtService;
    private final AuditService auditService;

    public record RegisterEdgeDeviceRequest(
            @NotNull UUID siteId,
            @NotBlank @Size(max = 255) String name,
            @Size(max = 64) String version
    ) {
    }

    public record RegisterEdgeDeviceResponse(
            UUID id,
            UUID tenantId,
            UUID siteId,
            String name,
            String status,
            String deviceToken
    ) {
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER')")
    @Operation(summary = "Register an edge device and return its one-time device token")
    public ResponseEntity<RegisterEdgeDeviceResponse> register(
            @Valid @RequestBody RegisterEdgeDeviceRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        siteRepository.findByIdAndTenantId(request.siteId(), tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Site not found for tenant"));

        String rawToken = jwtService.generateRefreshTokenValue();
        EdgeDevice device = new EdgeDevice();
        device.setTenantId(tenantId);
        device.setSiteId(request.siteId());
        device.setName(request.name().trim());
        device.setVersion(request.version());
        device.setTokenHash(jwtService.hashToken(rawToken));
        device.setStatus("PROVISIONED");
        device = edgeDeviceRepository.save(device);

        auditService.record(tenantId, actor.userId(), "EDGE_DEVICE_REGISTERED", "edge_devices", device.getId(), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(new RegisterEdgeDeviceResponse(
                device.getId(),
                device.getTenantId(),
                device.getSiteId(),
                device.getName(),
                device.getStatus(),
                rawToken
        ));
    }
}
