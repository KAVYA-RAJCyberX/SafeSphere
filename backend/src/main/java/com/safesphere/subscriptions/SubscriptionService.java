package com.safesphere.subscriptions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.auth.Role;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.EdgeDevice;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.licensing.LicenceSigner;
import com.safesphere.subscriptions.dto.CreatePlanRequest;
import com.safesphere.subscriptions.dto.CreateSubscriptionRequest;
import com.safesphere.subscriptions.dto.IssueRemoteCommandRequest;
import com.safesphere.subscriptions.dto.PlanResponse;
import com.safesphere.subscriptions.dto.PlatformTenantOverviewResponse;
import com.safesphere.subscriptions.dto.RemoteCommandResponse;
import com.safesphere.subscriptions.dto.SubscriptionResponse;
import com.safesphere.subscriptions.dto.VerifyApplyCommandRequest;
import com.safesphere.tenants.Tenant;
import com.safesphere.tenants.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private final SubscriptionPlanRepository planRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final RemoteCommandRepository commandRepository;
    private final TenantRepository tenantRepository;
    private final CameraRepository cameraRepository;
    private final EdgeDeviceRepository edgeDeviceRepository;
    private final LicenceSigner licenceSigner;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<PlanResponse> listPlans() {
        return planRepository.findByActiveTrueOrderByMaxCamerasAsc().stream()
                .map(this::toPlanResponse)
                .toList();
    }

    @Transactional
    public PlanResponse createPlan(CreatePlanRequest request, AuthenticatedUser actor, String clientIp) {
        String code = request.code().trim().toUpperCase();
        if (planRepository.findByCode(code).isPresent()) {
            throw new ConflictException("Plan code already exists: " + code);
        }
        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setCode(code);
        plan.setName(request.name().trim());
        plan.setBillingTerm(request.billingTerm().name());
        plan.setMaxCameras(request.maxCameras());
        plan.setMaxSites(request.maxSites());
        plan.setMaxUsers(request.maxUsers());
        plan.setEnabledModules(request.enabledModules().stream().map(String::toUpperCase).sorted().toList());
        plan.setEvidenceStorageGb(request.evidenceStorageGb());
        plan.setRetentionDays(request.retentionDays());
        plan.setSupportLevel(request.supportLevel().trim().toUpperCase());
        plan.setActive(true);
        plan = planRepository.save(plan);

        auditService.recordInCurrentTransaction(
                actor.tenantId(),
                actor.userId(),
                "SUBSCRIPTION_PLAN_CREATED",
                "subscription_plans",
                plan.getId(),
                clientIp
        );
        return toPlanResponse(plan);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listSubscriptions(AuthenticatedUser actor) {
        if (actor.role() == Role.PLATFORM_ADMIN || actor.role() == Role.PLATFORM_SUPPORT) {
            return subscriptionRepository.findAll().stream()
                    .map(this::toSubscriptionResponse)
                    .toList();
        }
        return subscriptionRepository.findByTenantIdOrderByCreatedAtDesc(actor.tenantId()).stream()
                .map(this::toSubscriptionResponse)
                .toList();
    }

    @Transactional
    public SubscriptionResponse createSubscription(
            CreateSubscriptionRequest request,
            AuthenticatedUser actor,
            String clientIp
    ) {
        if (request.expiryDate().isBefore(request.startDate())) {
            throw new ConflictException("Expiry date cannot be before start date");
        }
        tenantRepository.findById(request.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));

        SubscriptionPlan plan = null;
        if (request.planId() != null) {
            plan = planRepository.findById(request.planId())
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription plan not found"));
        }

        int maxCameras = request.maxCameras() != null ? request.maxCameras()
                : (plan != null ? plan.getMaxCameras() : 10);
        int maxSites = request.maxSites() != null ? request.maxSites()
                : (plan != null ? plan.getMaxSites() : 1);
        int maxUsers = request.maxUsers() != null ? request.maxUsers()
                : (plan != null ? plan.getMaxUsers() : 5);
        List<String> modules = request.enabledModules() != null && !request.enabledModules().isEmpty()
                ? request.enabledModules().stream().map(String::toUpperCase).sorted().toList()
                : (plan != null ? plan.getEnabledModules() : List.of("PPE", "ZONE"));

        TenantSubscription sub = new TenantSubscription();
        sub.setTenantId(request.tenantId());
        sub.setPlanId(plan != null ? plan.getId() : null);
        sub.setInstallationId(request.installationId().trim());
        sub.setState(SubscriptionState.ACTIVE.name());
        sub.setMaxCameras(maxCameras);
        sub.setMaxSites(maxSites);
        sub.setMaxUsers(maxUsers);
        sub.setEnabledModules(modules);
        sub.setStartDate(request.startDate());
        sub.setExpiryDate(request.expiryDate());
        sub.setGracePeriodDays(request.gracePeriodDays() != null ? request.gracePeriodDays() : 7);
        sub.setLastStateReason("Subscription created");
        sub = subscriptionRepository.save(sub);

        auditService.recordInCurrentTransaction(
                sub.getTenantId(),
                actor.userId(),
                "SUBSCRIPTION_CREATED",
                "tenant_subscriptions",
                sub.getId(),
                clientIp
        );
        return toSubscriptionResponse(sub);
    }

    @Transactional
    public RemoteCommandResponse issueCommand(
            UUID subscriptionId,
            IssueRemoteCommandRequest request,
            AuthenticatedUser actor,
            String clientIp
    ) {
        TenantSubscription sub = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));

        int ttlMinutes = request.ttlMinutes() != null && request.ttlMinutes() > 0 ? request.ttlMinutes() : 60;
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(ttlMinutes * 60L);
        String nonce = UUID.randomUUID().toString();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subscriptionId", sub.getId().toString());
        payload.put("tenantId", sub.getTenantId().toString());
        payload.put("installationId", sub.getInstallationId() != null ? sub.getInstallationId() : "default");
        payload.put("commandType", request.commandType().name());
        payload.put("nonce", nonce);
        payload.put("issuedAt", issuedAt.toString());
        payload.put("expiresAt", expiresAt.toString());
        if (request.reason() != null) payload.put("reason", request.reason());
        if (request.newExpiryDate() != null) payload.put("newExpiryDate", request.newExpiryDate().toString());
        if (request.maxCameras() != null) payload.put("maxCameras", request.maxCameras());
        if (request.maxSites() != null) payload.put("maxSites", request.maxSites());
        if (request.maxUsers() != null) payload.put("maxUsers", request.maxUsers());
        if (request.enabledModules() != null) payload.put("enabledModules", request.enabledModules());

        byte[] jsonBytes;
        try {
            jsonBytes = objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize remote command payload", ex);
        }
        String payloadBase64 = Base64.getEncoder().encodeToString(jsonBytes);
        String signatureBase64 = licenceSigner.signBytesToBase64(jsonBytes);

        RemoteCommand cmd = new RemoteCommand();
        cmd.setTenantId(sub.getTenantId());
        cmd.setSubscriptionId(sub.getId());
        cmd.setInstallationId(sub.getInstallationId() != null ? sub.getInstallationId() : "default");
        cmd.setCommandType(request.commandType().name());
        cmd.setPayload(payload);
        cmd.setPayloadBase64(payloadBase64);
        cmd.setSignatureBase64(signatureBase64);
        cmd.setAlgorithm(LicenceSigner.ALGORITHM);
        cmd.setNonce(nonce);
        cmd.setIssuedBy(actor.userId());
        cmd.setIssuedAt(issuedAt);
        cmd.setExpiresAt(expiresAt);
        cmd.setStatus(RemoteCommandStatus.ISSUED.name());
        cmd.setPreviousState(sub.getState());
        cmd = commandRepository.save(cmd);

        auditService.recordInCurrentTransaction(
                sub.getTenantId(),
                actor.userId(),
                "REMOTE_COMMAND_ISSUED_" + request.commandType().name(),
                "remote_commands",
                cmd.getId(),
                clientIp
        );
        return toCommandResponse(cmd);
    }

    @Transactional
    public RemoteCommandResponse verifyAndApplyCommand(
            UUID commandId,
            VerifyApplyCommandRequest request,
            AuthenticatedUser actor,
            String clientIp
    ) {
        RemoteCommand cmd = (actor.role() == Role.PLATFORM_ADMIN)
                ? commandRepository.findById(commandId)
                    .orElseThrow(() -> new ResourceNotFoundException("Remote command not found"))
                : commandRepository.findByIdAndTenantId(commandId, actor.tenantId())
                    .orElseThrow(() -> new ResourceNotFoundException("Remote command not found"));

        if (!RemoteCommandStatus.ISSUED.name().equals(cmd.getStatus())) {
            throw new ConflictException("Replay rejected: command already in status " + cmd.getStatus());
        }

        if (Instant.now().isAfter(cmd.getExpiresAt())) {
            cmd.setStatus(RemoteCommandStatus.EXPIRED.name());
            cmd.setResultMessage("Command expired before application");
            commandRepository.save(cmd);
            throw new ConflictException("Remote command has expired");
        }

        byte[] payloadBytes;
        try {
            payloadBytes = Base64.getDecoder().decode(request.payloadBase64());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid payloadBase64 encoding");
        }

        boolean validSig = licenceSigner.verifyBytesSignature(
                payloadBytes,
                request.signatureBase64(),
                request.algorithm()
        );
        if (!validSig || !cmd.getPayloadBase64().equals(request.payloadBase64())) {
            cmd.setStatus(RemoteCommandStatus.REJECTED.name());
            cmd.setResultMessage("Invalid or tampered digital signature");
            commandRepository.save(cmd);
            auditService.recordInCurrentTransaction(
                    cmd.getTenantId(),
                    actor.userId(),
                    "REMOTE_COMMAND_SIGNATURE_REJECTED",
                    "remote_commands",
                    cmd.getId(),
                    clientIp
            );
            throw new SecurityException("Invalid or tampered remote command signature");
        }

        TenantSubscription sub = subscriptionRepository.findById(cmd.getSubscriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));

        String previousState = sub.getState();
        applyCommandToSubscription(sub, cmd);
        subscriptionRepository.save(sub);

        cmd.setPreviousState(previousState);
        cmd.setNewState(sub.getState());
        cmd.setAppliedAt(Instant.now());
        cmd.setStatus(RemoteCommandStatus.APPLIED.name());
        cmd.setResultMessage("Command verified and applied. Customer data preserved; certified safety systems unaffected.");
        cmd = commandRepository.save(cmd);

        auditService.recordInCurrentTransaction(
                sub.getTenantId(),
                actor.userId(),
                "REMOTE_COMMAND_APPLIED_" + cmd.getCommandType(),
                "remote_commands",
                cmd.getId(),
                clientIp
        );
        return toCommandResponse(cmd);
    }

    @Transactional(readOnly = true)
    public List<RemoteCommandResponse> listCommands(UUID subscriptionId, AuthenticatedUser actor) {
        if (actor.role() == Role.PLATFORM_ADMIN || actor.role() == Role.PLATFORM_SUPPORT) {
            return commandRepository.findBySubscriptionIdOrderByCreatedAtDesc(subscriptionId).stream()
                    .map(this::toCommandResponse)
                    .toList();
        }
        return commandRepository.findBySubscriptionIdAndTenantIdOrderByCreatedAtDesc(subscriptionId, actor.tenantId())
                .stream()
                .map(this::toCommandResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PlatformTenantOverviewResponse> getPlatformOverview() {
        List<Tenant> tenants = tenantRepository.findAll();
        return tenants.stream().map(tenant -> {
            List<TenantSubscription> subs = subscriptionRepository.findByTenantIdOrderByCreatedAtDesc(tenant.getId());
            TenantSubscription latest = subs.isEmpty() ? null : subs.get(0);
            long registeredCameras = cameraRepository.countByTenantIdAndStatusNot(tenant.getId(), "DELETED");
            List<EdgeDevice> edgeDevices = edgeDeviceRepository.findAllByTenantId(tenant.getId());
            long onlineEdge = edgeDevices.stream()
                    .filter(d -> "ONLINE".equalsIgnoreCase(d.getStatus()))
                    .count();
            Instant lastHeartbeat = edgeDevices.stream()
                    .map(EdgeDevice::getLastHeartbeat)
                    .filter(java.util.Objects::nonNull)
                    .max(Instant::compareTo)
                    .orElse(null);
            String softwareVersion = edgeDevices.stream()
                    .map(EdgeDevice::getVersion)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(null);
            return new PlatformTenantOverviewResponse(
                    tenant.getId(),
                    tenant.getName(),
                    tenant.getSlug(),
                    tenant.getStatus(),
                    latest != null ? latest.getId() : null,
                    latest != null ? latest.getInstallationId() : null,
                    latest != null ? latest.getState() : "NONE",
                    latest != null ? latest.getMaxCameras() : 0,
                    registeredCameras,
                    onlineEdge,
                    edgeDevices.size(),
                    lastHeartbeat,
                    softwareVersion,
                    latest != null ? latest.getEnabledModules() : List.of(),
                    latest != null ? latest.getExpiryDate() : null,
                    latest != null ? latest.getGracePeriodDays() : 0
            );
        }).toList();
    }

    private void applyCommandToSubscription(TenantSubscription sub, RemoteCommand cmd) {
        Map<String, Object> payload = cmd.getPayload();
        String reason = payload.get("reason") != null ? payload.get("reason").toString() : cmd.getCommandType();
        RemoteCommandType type = RemoteCommandType.valueOf(cmd.getCommandType());
        switch (type) {
            case ACTIVATE, REACTIVATE -> {
                sub.setState(SubscriptionState.ACTIVE.name());
                sub.setLastStateReason(reason);
            }
            case SUSPEND -> {
                sub.setState(SubscriptionState.SUSPENDED.name());
                sub.setLastStateReason(reason);
            }
            case RENEW -> {
                if (payload.get("newExpiryDate") != null) {
                    sub.setExpiryDate(LocalDate.parse(payload.get("newExpiryDate").toString()));
                }
                sub.setState(SubscriptionState.ACTIVE.name());
                sub.setLastStateReason(reason);
            }
            case UPDATE_LIMITS -> {
                if (payload.get("maxCameras") instanceof Number n) sub.setMaxCameras(n.intValue());
                if (payload.get("maxSites") instanceof Number n) sub.setMaxSites(n.intValue());
                if (payload.get("maxUsers") instanceof Number n) sub.setMaxUsers(n.intValue());
                sub.setLastStateReason(reason);
            }
            case UPDATE_MODULES -> {
                if (payload.get("enabledModules") instanceof List<?> list) {
                    sub.setEnabledModules(list.stream().map(Object::toString).map(String::toUpperCase).sorted().toList());
                }
                sub.setLastStateReason(reason);
            }
        }
    }

    private PlanResponse toPlanResponse(SubscriptionPlan p) {
        return new PlanResponse(
                p.getId(), p.getCode(), p.getName(), p.getBillingTerm(),
                p.getMaxCameras(), p.getMaxSites(), p.getMaxUsers(),
                p.getEnabledModules(), p.getEvidenceStorageGb(), p.getRetentionDays(),
                p.getSupportLevel(), p.isActive(), p.getCreatedAt(), p.getUpdatedAt()
        );
    }

    private SubscriptionResponse toSubscriptionResponse(TenantSubscription s) {
        return new SubscriptionResponse(
                s.getId(), s.getTenantId(), s.getPlanId(), s.getInstallationId(),
                s.getState(), s.getMaxCameras(), s.getMaxSites(), s.getMaxUsers(),
                s.getEnabledModules(), s.getStartDate(), s.getExpiryDate(),
                s.getGracePeriodDays(), s.getLastStateReason(), s.getCreatedAt(), s.getUpdatedAt()
        );
    }

    private RemoteCommandResponse toCommandResponse(RemoteCommand c) {
        return new RemoteCommandResponse(
                c.getId(), c.getTenantId(), c.getSubscriptionId(), c.getInstallationId(),
                c.getCommandType(), c.getPayload(), c.getPayloadBase64(), c.getSignatureBase64(),
                c.getAlgorithm(), c.getNonce(), c.getIssuedBy(), c.getIssuedAt(), c.getExpiresAt(),
                c.getStatus(), c.getPreviousState(), c.getNewState(), c.getAppliedAt(),
                c.getResultMessage(), c.getCreatedAt()
        );
    }
}
