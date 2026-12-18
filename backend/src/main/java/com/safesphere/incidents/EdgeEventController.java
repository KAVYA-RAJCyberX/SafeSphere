package com.safesphere.incidents;

import com.safesphere.incidents.dto.EdgeEventRequest;
import com.safesphere.incidents.dto.EdgeEventResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/edge")
@RequiredArgsConstructor
@Tag(name = "Edge Ingestion", description = "Outbound event ingestion from site edge agents")
public class EdgeEventController {

    public static final String EDGE_TOKEN_HEADER = "X-Edge-Device-Token";

    private final EdgeEventIngestionService ingestionService;

    @PostMapping("/events")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Ingest a detection event from an authenticated edge device")
    public ResponseEntity<EdgeEventResponse> ingestEvent(
            @RequestHeader(value = EDGE_TOKEN_HEADER, required = false) String deviceToken,
            @Valid @RequestBody EdgeEventRequest request,
            HttpServletRequest httpRequest
    ) {
        EdgeEventResponse response = ingestionService.ingest(deviceToken, request, httpRequest.getRemoteAddr());
        HttpStatus status = response.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }
}
