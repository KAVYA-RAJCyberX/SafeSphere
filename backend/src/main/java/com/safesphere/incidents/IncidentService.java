package com.safesphere.incidents;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.auth.Role;
import com.safesphere.auth.User;
import com.safesphere.auth.UserRepository;
import com.safesphere.common.exception.ConflictException;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.incidents.dto.UpdateIncidentStatusRequest;
import com.safesphere.notifications.NotificationPayload;
import com.safesphere.notifications.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final IncidentStreamService incidentStreamService;

    @Value("${safesphere.incidents.escalation-timeout-minutes:15}")
    private long escalationTimeoutMinutes = 15;

    @Transactional(readOnly = true)
    public List<IncidentResponse> listIncidents(UUID tenantId) {
        return listIncidents(tenantId, null);
    }

    @Transactional(readOnly = true)
    public List<IncidentResponse> listIncidents(UUID tenantId, UUID siteId) {
        List<Incident> list = (siteId != null)
                ? incidentRepository.findAllByTenantIdAndSiteIdOrderByCreatedAtDesc(tenantId, siteId)
                : incidentRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId);
        return list.stream().map(IncidentService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public IncidentResponse getIncident(UUID id, UUID tenantId) {
        Incident incident = incidentRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));
        return toResponse(incident);
    }

    @Transactional
    public IncidentResponse updateStatus(
            UUID id,
            UpdateIncidentStatusRequest request,
            AuthenticatedUser actor,
            String clientIp
    ) {
        Incident incident = incidentRepository.findByIdAndTenantId(id, actor.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found"));

        IncidentStatus current = incident.getStatus();
        IncidentStatus target = request.status();
        if (!current.canTransitionTo(target)) {
            throw new ConflictException("Invalid incident status transition: " + current + " -> " + target);
        }

        Instant now = Instant.now();
        incident.setStatus(target);
        if (request.assignedTo() != null) {
            incident.setAssignedTo(request.assignedTo());
        }
        if (request.notes() != null) {
            incident.setNotes(request.notes());
        }
        if (target == IncidentStatus.ACKNOWLEDGED) {
            incident.setAcknowledgedAt(now);
        } else if (target == IncidentStatus.RESOLVED) {
            incident.setResolvedAt(now);
        } else if (target == IncidentStatus.FALSE_POSITIVE) {
            incident.setResolvedAt(now);
            incident.setFalsePositiveReason(request.falsePositiveReason());
        }

        incident = incidentRepository.save(incident);
        auditService.recordInCurrentTransaction(
                actor.tenantId(),
                actor.userId(),
                "INCIDENT_" + target.name(),
                "incidents",
                incident.getId(),
                clientIp
        );

        IncidentResponse response = toResponse(incident);
        incidentStreamService.publish(actor.tenantId(), "incident-updated", response);
        return response;
    }

    @Scheduled(fixedDelayString = "${safesphere.incidents.escalation-check-ms:60000}")
    @Transactional
    public void scheduledEscalationCheck() {
        escalateUnacknowledgedIncidents(Instant.now());
    }

    @Transactional
    public int escalateUnacknowledgedIncidents(Instant now) {
        Instant cutoff = now.minus(escalationTimeoutMinutes, ChronoUnit.MINUTES);
        List<Incident> overdue = incidentRepository
                .findAllByStatusAndEscalatedAtIsNullAndCreatedAtBefore(IncidentStatus.OPEN, cutoff);

        for (Incident incident : overdue) {
            incident.setEscalatedAt(now);
            incidentRepository.save(incident);

            List<User> siteManagers = userRepository.findAllByTenantIdAndRole(incident.getTenantId(), Role.SITE_MANAGER);
            for (User manager : siteManagers) {
                notificationService.notifyAll(new NotificationPayload(
                        incident.getTenantId(),
                        incident.getId(),
                        "Escalation: Unacknowledged Safety Incident",
                        "Incident " + incident.getId() + " has not been acknowledged within " + escalationTimeoutMinutes + " minutes.",
                        manager.getEmail(),
                        now
                ));
            }
            if (siteManagers.isEmpty()) {
                log.warn("No SITE_MANAGER found to escalate incidentId={} tenantId={}", incident.getId(), incident.getTenantId());
            }

            auditService.recordInCurrentTransaction(
                    incident.getTenantId(),
                    null,
                    "INCIDENT_ESCALATED",
                    "incidents",
                    incident.getId(),
                    "scheduler"
            );
            incidentStreamService.publish(incident.getTenantId(), "incident-escalated", toResponse(incident));
        }
        return overdue.size();
    }

    public static IncidentResponse toResponse(Incident incident) {
        return new IncidentResponse(
                incident.getId(),
                incident.getTenantId(),
                incident.getEventId(),
                incident.getStatus(),
                incident.getAssignedTo(),
                incident.getNotes(),
                incident.getFalsePositiveReason(),
                incident.getAcknowledgedAt(),
                incident.getResolvedAt(),
                incident.getEscalatedAt(),
                incident.getCreatedAt(),
                incident.getUpdatedAt()
        );
    }
}
