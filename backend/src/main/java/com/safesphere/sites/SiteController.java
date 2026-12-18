package com.safesphere.sites;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.common.dto.PageResponse;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.common.tenant.TenantContext;
import com.safesphere.sites.dto.CreateSiteRequest;
import com.safesphere.sites.dto.SiteResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sites")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Sites", description = "Factory and warehouse site endpoints")
public class SiteController {

    private final SiteRepository siteRepository;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "List sites for the current tenant with pagination, search, and sorting")
    public ResponseEntity<PageResponse<SiteResponse>> listSites(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        Page<SiteResponse> page = siteRepository.searchByTenantId(tenantId, search, pageable)
                .map(this::toResponse);
        return ResponseEntity.ok(PageResponse.from(page));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get a site by ID within the current tenant")
    public ResponseEntity<SiteResponse> getSite(@PathVariable UUID id) {
        UUID tenantId = TenantContext.requireTenantId();
        Site site = siteRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Site not found"));
        return ResponseEntity.ok(toResponse(site));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN')")
    @Operation(summary = "Create a site in the current tenant")
    public ResponseEntity<SiteResponse> createSite(
            @Valid @RequestBody CreateSiteRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        Site site = new Site();
        site.setTenantId(tenantId);
        site.setName(request.name().trim());
        site.setLocation(request.location());
        site.setTimezone(request.timezone() != null && !request.timezone().isBlank()
                ? request.timezone().trim()
                : "Asia/Kolkata");
        site.setStatus("ACTIVE");
        site = siteRepository.save(site);

        auditService.record(tenantId, actor.userId(), "SITE_CREATED", "sites", site.getId(), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(site));
    }

    private SiteResponse toResponse(Site s) {
        return new SiteResponse(
                s.getId(),
                s.getTenantId(),
                s.getName(),
                s.getLocation(),
                s.getTimezone(),
                s.getStatus(),
                s.getCreatedAt(),
                s.getUpdatedAt()
        );
    }
}
