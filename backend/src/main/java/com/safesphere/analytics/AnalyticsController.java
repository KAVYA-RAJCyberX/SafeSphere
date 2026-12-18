package com.safesphere.analytics;

import com.safesphere.analytics.dto.AnalyticsSummaryResponse;
import com.safesphere.analytics.dto.IncidentReportRow;
import com.safesphere.analytics.dto.TimeSeriesPoint;
import com.safesphere.common.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Analytics", description = "Tenant-scoped safety analytics and CSV/PDF report exports")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final IncidentReportExporter reportExporter;

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get incident summary metrics, breakdowns, average acknowledge time, false-positive rate, and top zones")
    public ResponseEntity<AnalyticsSummaryResponse> summary(
            @RequestParam(defaultValue = "5") int topZonesLimit
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        return ResponseEntity.ok(analyticsService.getSummary(tenantId, topZonesLimit));
    }

    @GetMapping("/incidents/timeseries")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Get incidents grouped per day or per week")
    public ResponseEntity<List<TimeSeriesPoint>> timeSeries(
            @RequestParam(defaultValue = "day") String bucket
    ) {
        UUID tenantId = TenantContext.requireTenantId();
        return ResponseEntity.ok(analyticsService.getIncidentsTimeSeries(tenantId, bucket));
    }

    @GetMapping(value = "/reports/incidents.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Export tenant-scoped incident report as CSV")
    public ResponseEntity<byte[]> exportCsv() {
        List<IncidentReportRow> rows = analyticsService.getIncidentReportRows(TenantContext.requireTenantId());
        byte[] csv = reportExporter.toCsv(rows);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=incidents-report.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @GetMapping(value = "/reports/incidents.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','TENANT_ADMIN','SITE_MANAGER','SAFETY_OFFICER','VIEWER')")
    @Operation(summary = "Export tenant-scoped incident report as PDF")
    public ResponseEntity<byte[]> exportPdf() {
        List<IncidentReportRow> rows = analyticsService.getIncidentReportRows(TenantContext.requireTenantId());
        byte[] pdf = reportExporter.toPdf(rows);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=incidents-report.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
