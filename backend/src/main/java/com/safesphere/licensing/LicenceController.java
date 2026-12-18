package com.safesphere.licensing;

import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.licensing.dto.CreateLicenceRequest;
import com.safesphere.licensing.dto.ExtendLicenceRequest;
import com.safesphere.licensing.dto.LicenceResponse;
import com.safesphere.licensing.dto.LicenceValidationResponse;
import com.safesphere.licensing.dto.SignedLicenceFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/licences")
@RequiredArgsConstructor
@Tag(name = "Licensing", description = "Licence lifecycle management and signed edge validation")
public class LicenceController {

    private final LicenceService licenceService;
    private final LicenceSigner licenceSigner;

    @PostMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a new site licence (platform admin only)")
    public ResponseEntity<LicenceResponse> createLicence(
            @Valid @RequestBody CreateLicenceRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        LicenceResponse created = licenceService.createLicence(request, actor, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get licence details")
    public ResponseEntity<LicenceResponse> getLicence(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(licenceService.getLicence(id, actor));
    }

    @PostMapping("/{id}/extend")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Extend a licence expiry date (platform admin only)")
    public ResponseEntity<LicenceResponse> extendLicence(
            @PathVariable UUID id,
            @Valid @RequestBody ExtendLicenceRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(licenceService.extendLicence(id, request.newExpiryDate(), actor, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Suspend a licence (platform admin only)")
    public ResponseEntity<LicenceResponse> suspendLicence(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(licenceService.suspendLicence(id, actor, httpRequest.getRemoteAddr()));
    }

    @GetMapping("/{id}/signed-file")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Download RSA-signed licence file for the edge agent")
    public ResponseEntity<SignedLicenceFile> getSignedLicenceFile(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(licenceService.issueSignedLicenceFile(id, actor));
    }

    @PostMapping("/validate")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Validate an RSA-signed licence file for the edge agent")
    public ResponseEntity<LicenceValidationResponse> validateSignedLicence(
            @Valid @RequestBody SignedLicenceFile file
    ) {
        return ResponseEntity.ok(licenceService.validateSignedLicence(file, LocalDate.now()));
    }

    @GetMapping("/public-key")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get RSA public key (X.509 Base64) used to verify signed licence files")
    public ResponseEntity<Map<String, String>> getPublicKey() {
        return ResponseEntity.ok(Map.of(
                "algorithm", LicenceSigner.ALGORITHM,
                "publicKeyBase64", licenceSigner.getPublicKeyBase64()
        ));
    }
}
