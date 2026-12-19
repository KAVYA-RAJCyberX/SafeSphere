package com.safesphere.incidents;

import com.safesphere.audit.AuditService;
import com.safesphere.auth.JwtService;
import com.safesphere.cameras.CameraRepository;
import com.safesphere.cameras.EdgeDevice;
import com.safesphere.cameras.EdgeDeviceRepository;
import com.safesphere.common.exception.ResourceNotFoundException;
import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import com.safesphere.incidents.dto.IncidentResponse;
import com.safesphere.notifications.NotificationPayload;
import com.safesphere.notifications.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EdgeEventIngestionService {

    private final EdgeDeviceRepository edgeDeviceRepository;
    private final CameraRepository cameraRepository;
    private final DetectionEventRepository detectionEventRepository;
    private final IncidentRepository incidentRepository;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final IncidentStreamService incidentStreamService;

    @Value("${safesphere.incidents.dedup-window-seconds:60}")
    private long dedupWindowSeconds = 60;

    @Transactional
    public EdgeEventResponse ingest(String rawDeviceToken, EdgeEventRequest request, String clientIp) {
        return ingest(rawDeviceToken, request, null, clientIp);
    }

    @Transactional
    public EdgeEventResponse ingest(
            String rawDeviceToken,
            EdgeEventRequest request,
            String idempotencyKey,
            String clientIp
    ) {
        if (rawDeviceToken == null || rawDeviceToken.isBlank()) {
            throw new BadCredentialsException("Missing edge device token");
        }
        String tokenHash = jwtService.hashToken(rawDeviceToken.trim());
        EdgeDevice device = edgeDeviceRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid edge device token"));

        UUID tenantId = device.getTenantId();
        device.setLastHeartbeat(Instant.now());
        device.setStatus("ONLINE");
        edgeDeviceRepository.save(device);

        cameraRepository.findByIdAndTenantId(request.cameraId(), tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Camera not found for edge device tenant"));

        String normalizedIdem = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey.trim()
                : null;
        if (normalizedIdem != null) {
            Optional<DetectionEvent> byIdem = detectionEventRepository
                    .findByTenantIdAndIdempotencyKey(tenantId, normalizedIdem);
            if (byIdem.isPresent()) {
                DetectionEvent existingEvent = byIdem.get();
                Incident existingIncident = incidentRepository
                        .findFirstByEventIdAndTenantId(existingEvent.getId(), tenantId)
                        .orElseThrow(() -> new IllegalStateException("Existing event missing linked incident"));
                return new EdgeEventResponse(
                        existingEvent.getId(),
                        existingIncident.getId(),
                        true,
                        existingIncident.getStatus(),
                        "Duplicate event suppressed by Idempotency-Key"
                );
            }
        }

        String type = request.type().trim().toUpperCase();
        String zoneName = request.zoneName().trim();
        Instant windowStart = request.timestamp().minusSeconds(dedupWindowSeconds);

        Optional<DetectionEvent> duplicateOpt = detectionEventRepository
                .findFirstByTenantIdAndCameraIdAndTypeAndZoneNameAndEventTimestampGreaterThanEqualOrderByEventTimestampDesc(
                        tenantId,
                        request.cameraId(),
                        type,
                        zoneName,
                        windowStart
                );

        if (duplicateOpt.isPresent()) {
            DetectionEvent existingEvent = duplicateOpt.get();
            Incident existingIncident = incidentRepository.findFirstByEventIdAndTenantId(existingEvent.getId(), tenantId)
                    .orElseThrow(() -> new IllegalStateException("Existing event missing linked incident"));
            return new EdgeEventResponse(
                    existingEvent.getId(),
                    existingIncident.getId(),
                    true,
                    existingIncident.getStatus(),
                    "Duplicate event suppressed within " + dedupWindowSeconds + "s window"
            );
        }

        DetectionEvent event = new DetectionEvent();
        event.setTenantId(tenantId);
        event.setCameraId(request.cameraId());
        event.setType(type);
        event.setZoneName(zoneName);
        event.setConfidence(request.confidence());
        event.setEventTimestamp(request.timestamp());
        event.setBbox(request.bbox());
        event.setEvidencePath(request.evidencePath());
        event.setIdempotencyKey(normalizedIdem);
        event = detectionEventRepository.save(event);

        Incident incident = new Incident();
        incident.setTenantId(tenantId);
        incident.setEventId(event.getId());
        incident.setStatus(IncidentStatus.OPEN);
        incident = incidentRepository.save(incident);

        auditService.recordInCurrentTransaction(tenantId, null, "INCIDENT_CREATED", "incidents", incident.getId(), clientIp);

        IncidentResponse responseDto = IncidentService.toResponse(incident);
        incidentStreamService.publish(tenantId, "incident-created", responseDto);
        notificationService.notifyAll(new NotificationPayload(
                tenantId,
                incident.getId(),
                "Advisory Alert: " + type + " in " + zoneName,
                "New advisory safety incident created (eventId=" + event.getId() + ")",
                null,
                Instant.now()
        ));

        return new EdgeEventResponse(
                event.getId(),
                incident.getId(),
                false,
                incident.getStatus(),
                "Event ingested and incident created"
        );
    }
}
