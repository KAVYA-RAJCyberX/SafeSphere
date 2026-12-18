package com.safesphere.licensing;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.licensing.dto.CreateLicenceRequest;
import com.safesphere.licensing.dto.LicenceResponse;
import com.safesphere.licensing.dto.LicenceValidationResponse;
import com.safesphere.licensing.dto.SignedLicenceFile;
import com.safesphere.licensing.dto.SignedLicencePayload;
import com.safesphere.sites.SiteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LicenceService {

    public static final int GRACE_PERIOD_DAYS = 7;
    public static final int EXPIRING_SOON_DAYS = 30;

    private final LicenceRepository licenceRepository;
    private final SiteRepository siteRepository;
    private final LicenceSigner licenceSigner;
    private final AuditService auditService;

    @Transactional
    public LicenceResponse createLicence(CreateLicenceRequest request, AuthenticatedUser actor, String clientIp) {
        if (request.expiryDate().isBefore(request.startDate())) {
            throw new ConflictException("Expiry date cannot be before start date");
        }
        siteRepository.findByIdAndTenantId(request.siteId(), request.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Site not found for tenant"));

        Licence licence = new Licence();
        licence.setTenantId(request.tenantId());
        licence.setSiteId(request.siteId());
        licence.setMaxCameras(request.maxCameras());
        licence.setModules(request.modules().stream().map(Enum::name).sorted().toList());
        licence.setStartDate(request.startDate());
        licence.setExpiryDate(request.expiryDate());
        licence.setStatus(LicenceStatus.ACTIVE.name());
        licence = licenceRepository.save(licence);

        auditService.recordInCurrentTransaction(
                licence.getTenantId(),
                actor.userId(),
                "LICENCE_CREATED",
                "licences",
                licence.getId(),
                clientIp
        );
        return toResponse(licence, LocalDate.now());
    }

    @Transactional(readOnly = true)
    public LicenceResponse getLicence(UUID id, AuthenticatedUser actor) {
        Licence licence = findAccessibleLicence(id, actor);
        return toResponse(licence, LocalDate.now());
    }

    @Transactional
    public LicenceResponse extendLicence(UUID id, LocalDate newExpiryDate, AuthenticatedUser actor, String clientIp) {
        Licence licence = licenceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Licence not found"));
        if (newExpiryDate.isBefore(licence.getStartDate())) {
            throw new ConflictException("New expiry date cannot be before start date");
        }
        licence.setExpiryDate(newExpiryDate);
        if (newExpiryDate.isAfter(LocalDate.now().plusDays(EXPIRING_SOON_DAYS))) {
            licence.setExpiringSoonFlaggedAt(null);
        }
        if (LicenceStatus.EXPIRED.name().equals(licence.getStatus())
                || LicenceStatus.GRACE_PERIOD.name().equals(licence.getStatus())) {
            licence.setStatus(LicenceStatus.ACTIVE.name());
        }
        licence = licenceRepository.save(licence);

        auditService.recordInCurrentTransaction(
                licence.getTenantId(),
                actor.userId(),
                "LICENCE_EXTENDED",
                "licences",
                licence.getId(),
                clientIp
        );
        return toResponse(licence, LocalDate.now());
    }

    @Transactional
    public LicenceResponse suspendLicence(UUID id, AuthenticatedUser actor, String clientIp) {
        Licence licence = licenceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Licence not found"));
        licence.setStatus(LicenceStatus.SUSPENDED.name());
        licence = licenceRepository.save(licence);

        auditService.recordInCurrentTransaction(
                licence.getTenantId(),
                actor.userId(),
                "LICENCE_SUSPENDED",
                "licences",
                licence.getId(),
                clientIp
        );
        return toResponse(licence, LocalDate.now());
    }

    @Transactional(readOnly = true)
    public SignedLicenceFile issueSignedLicenceFile(UUID id, AuthenticatedUser actor) {
        Licence licence = findAccessibleLicence(id, actor);
        SignedLicencePayload payload = new SignedLicencePayload(
                licence.getId(),
                licence.getTenantId(),
                licence.getSiteId(),
                licence.getMaxCameras(),
                licence.getModules(),
                licence.getStartDate(),
                licence.getExpiryDate(),
                licence.getStatus(),
                Instant.now()
        );
        return licenceSigner.sign(payload);
    }

    @Transactional(readOnly = true)
    public LicenceValidationResponse validateSignedLicence(SignedLicenceFile file, LocalDate today) {
        Optional<SignedLicencePayload> decodedOpt = licenceSigner.verifyAndDecode(file);
        if (decodedOpt.isEmpty()) {
            return new LicenceValidationResponse(
                    false,
                    null,
                    "INVALID_SIGNATURE",
                    0,
                    List.of(),
                    false,
                    null,
                    "Invalid or tampered licence signature"
            );
        }

        SignedLicencePayload payload = decodedOpt.get();
        String authoritativeStatus = payload.status();
        LocalDate startDate = payload.startDate();
        LocalDate expiryDate = payload.expiryDate();
        int maxCameras = payload.maxCameras();
        List<String> modules = payload.modules();

        // Check DB record if available so revocations/suspensions take effect immediately
        Optional<Licence> dbOpt = licenceRepository.findById(payload.licenceId());
        if (dbOpt.isPresent()) {
            Licence dbLicence = dbOpt.get();
            authoritativeStatus = dbLicence.getStatus();
            startDate = dbLicence.getStartDate();
            expiryDate = dbLicence.getExpiryDate();
            maxCameras = dbLicence.getMaxCameras();
            modules = dbLicence.getModules();
        }

        if (LicenceStatus.SUSPENDED.name().equalsIgnoreCase(authoritativeStatus)) {
            return new LicenceValidationResponse(
                    false,
                    payload.licenceId(),
                    LicenceStatus.SUSPENDED.name(),
                    0,
                    List.of(),
                    false,
                    null,
                    "Licence is suspended"
            );
        }

        if (today.isBefore(startDate)) {
            return new LicenceValidationResponse(
                    false,
                    payload.licenceId(),
                    "NOT_YET_VALID",
                    0,
                    List.of(),
                    false,
                    null,
                    "Licence start date is in the future"
            );
        }

        LocalDate graceEnd = expiryDate.plusDays(GRACE_PERIOD_DAYS);
        if (today.isAfter(graceEnd)) {
            return new LicenceValidationResponse(
                    false,
                    payload.licenceId(),
                    LicenceStatus.EXPIRED.name(),
                    0,
                    List.of(),
                    false,
                    graceEnd,
                    "Licence expired beyond 7-day grace period; modules disabled"
            );
        }

        if (today.isAfter(expiryDate)) {
            return new LicenceValidationResponse(
                    true,
                    payload.licenceId(),
                    LicenceStatus.GRACE_PERIOD.name(),
                    maxCameras,
                    modules,
                    true,
                    graceEnd,
                    "Licence is in 7-day grace period"
            );
        }

        boolean expiringSoon = !today.plusDays(EXPIRING_SOON_DAYS).isBefore(expiryDate);
        return new LicenceValidationResponse(
                true,
                payload.licenceId(),
                expiringSoon ? LicenceStatus.EXPIRING_SOON.name() : LicenceStatus.ACTIVE.name(),
                maxCameras,
                modules,
                false,
                graceEnd,
                "Licence is valid"
        );
    }

    @Scheduled(cron = "${safesphere.licensing.expiry-check-cron:0 0 2 * * *}")
    @Transactional
    public void scheduledExpiryCheck() {
        flagExpiringSoonLicences(LocalDate.now());
    }

    @Transactional
    public int flagExpiringSoonLicences(LocalDate today) {
        LocalDate threshold = today.plusDays(EXPIRING_SOON_DAYS);
        List<Licence> expiring = licenceRepository.findUnflaggedExpiringBetween(today, threshold);
        Instant now = Instant.now();
        for (Licence licence : expiring) {
            licence.setExpiringSoonFlaggedAt(now);
            licenceRepository.save(licence);
            log.warn("Licence expiring soon: id={} tenantId={} siteId={} expiryDate={}",
                    licence.getId(), licence.getTenantId(), licence.getSiteId(), licence.getExpiryDate());
            auditService.recordInCurrentTransaction(
                    licence.getTenantId(),
                    null,
                    "LICENCE_EXPIRING_SOON",
                    "licences",
                    licence.getId(),
                    "scheduler"
            );
        }
        return expiring.size();
    }

    private Licence findAccessibleLicence(UUID id, AuthenticatedUser actor) {
        if (actor.role().name().equals("PLATFORM_ADMIN")) {
            return licenceRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Licence not found"));
        }
        return licenceRepository.findByIdAndTenantId(id, actor.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Licence not found"));
    }

    private LicenceResponse toResponse(Licence licence, LocalDate today) {
        LocalDate graceEnd = licence.getExpiryDate().plusDays(GRACE_PERIOD_DAYS);
        boolean suspended = LicenceStatus.SUSPENDED.name().equalsIgnoreCase(licence.getStatus());
        boolean inGrace = !suspended && today.isAfter(licence.getExpiryDate()) && !today.isAfter(graceEnd);
        boolean expiredBeyondGrace = today.isAfter(graceEnd);
        boolean modulesEnabled = !suspended && !expiredBeyondGrace && !today.isBefore(licence.getStartDate());

        String effectiveStatus = licence.getStatus();
        if (!suspended) {
            if (expiredBeyondGrace) {
                effectiveStatus = LicenceStatus.EXPIRED.name();
            } else if (inGrace) {
                effectiveStatus = LicenceStatus.GRACE_PERIOD.name();
            } else if (!today.plusDays(EXPIRING_SOON_DAYS).isBefore(licence.getExpiryDate())) {
                effectiveStatus = LicenceStatus.EXPIRING_SOON.name();
            }
        }

        return new LicenceResponse(
                licence.getId(),
                licence.getTenantId(),
                licence.getSiteId(),
                licence.getMaxCameras(),
                licence.getModules(),
                licence.getStartDate(),
                licence.getExpiryDate(),
                effectiveStatus,
                inGrace,
                modulesEnabled,
                licence.getExpiringSoonFlaggedAt(),
                licence.getCreatedAt(),
                licence.getUpdatedAt()
        );
    }
}
