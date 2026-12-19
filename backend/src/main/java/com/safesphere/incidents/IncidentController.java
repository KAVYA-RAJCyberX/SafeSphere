package com.safesphere.incidents;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.common.storage.MinioPresignService;
import com.safesphere.common.tenant.TenantContext;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.incidents.dto.UpdateIncidentStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Incidents", description = "Incident workflow, false-positive feedback, and live SSE stream")
public class IncidentController {

    private final IncidentService incidentService;
    private final IncidentStreamService incidentStreamService;
    private final IncidentRepository incidentRepository;
    private final DetectionEventRepository detectionEventRepository;
    private final MinioPresignService minioPresignService;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "List incidents for the current tenant (optionally filtered by siteId)")
    public ResponseEntity<List<IncidentResponse>> listIncidents(
            @org.springframework.web.bind.annotation.RequestParam(required = false) UUID siteId
    ) {
        return ResponseEntity.ok(incidentService.listIncidents(TenantContext.requireTenantId(), siteId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get incident by ID within the current tenant")
    public ResponseEntity<IncidentResponse> getIncident(@PathVariable UUID id) {
        return ResponseEntity.ok(incidentService.getIncident(id, TenantContext.requireTenantId()));
    }

    @GetMapping("/{id}/evidence-url")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Issue a tenant-scoped pre-signed MinIO download URL for incident evidence snapshot")
    public ResponseEntity<MinioPresignService.PresignedUrlResult> getEvidenceUrl(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        Incident incident = incidentRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        DetectionEvent event = detectionEventRepository.findByIdAndTenantId(incident.getEventId(), tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Linked detection event not found"));
        if (event.getEvidencePath() == null || event.getEvidencePath().isBlank()) {
            throw new ResourceNotFoundException("No evidence snapshot linked to this incident");
        }
        MinioPresignService.PresignedUrlResult result =
                minioPresignService.createPresignedGetUrl(tenantId, event.getEvidencePath());
        auditService.recordInCurrentTransaction(
                tenantId,
                actor.userId(),
                "EVIDENCE_DOWNLOAD_URL_ISSUED",
                "incidents",
                incident.getId(),
                httpRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(result);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER')")
    @Operation(summary = "Transition incident status (OPEN -> ACKNOWLEDGED -> RESOLVED or FALSE_POSITIVE)")
    public ResponseEntity<IncidentResponse> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateIncidentStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(incidentService.updateStatus(id, request, actor, httpRequest.getRemoteAddr()));
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Subscribe to live tenant-scoped incident updates via Server-Sent Events")
    public SseEmitter streamIncidents() {
        return incidentStreamService.subscribe(TenantContext.requireTenantId());
    }
}
