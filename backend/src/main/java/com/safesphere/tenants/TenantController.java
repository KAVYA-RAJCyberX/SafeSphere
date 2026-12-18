package com.safesphere.tenants;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.common.dto.PageResponse;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.tenants.dto.CreateTenantRequest;
import com.safesphere.tenants.dto.TenantResponse;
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

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Tenants", description = "Customer tenant management endpoints")
public class TenantController {

    private final TenantRepository tenantRepository;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List tenants with pagination, search, and sorting (platform admin only)")
    public ResponseEntity<PageResponse<TenantResponse>> listTenants(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        Page<TenantResponse> page = tenantRepository.search(search, pageable).map(this::toResponse);
        return ResponseEntity.ok(PageResponse.from(page));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN') or (hasRole('TENANT_ADMIN') and #id == authentication.principal.tenantId)")
    @Operation(summary = "Get tenant by ID")
    public ResponseEntity<TenantResponse> getTenant(@PathVariable UUID id) {
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));
        return ResponseEntity.ok(toResponse(tenant));
    }

    @PostMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Create a tenant (platform admin only)")
    public ResponseEntity<TenantResponse> createTenant(
            @Valid @RequestBody CreateTenantRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        String slug = request.slug().trim().toLowerCase(Locale.ROOT);
        if (tenantRepository.findBySlug(slug).isPresent()) {
            throw new ConflictException("Tenant slug already exists: " + slug);
        }
        Tenant tenant = new Tenant();
        tenant.setName(request.name().trim());
        tenant.setSlug(slug);
        tenant.setStatus("ACTIVE");
        tenant = tenantRepository.save(tenant);

        auditService.record(tenant.getId(), actor.userId(), "TENANT_CREATED", "tenants", tenant.getId(), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(tenant));
    }

    private TenantResponse toResponse(Tenant t) {
        return new TenantResponse(
                t.getId(),
                t.getName(),
                t.getSlug(),
                t.getStatus(),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }
}
