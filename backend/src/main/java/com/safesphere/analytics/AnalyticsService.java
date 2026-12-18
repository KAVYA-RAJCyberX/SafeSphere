package com.safesphere.analytics;

import com.safesphere.analytics.dto.AnalyticsSummaryResponse;
import com.safesphere.analytics.dto.BreakdownCount;
import com.safesphere.analytics.dto.IncidentReportRow;
import com.safesphere.analytics.dto.TimeSeriesPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public List<TimeSeriesPoint> getIncidentsTimeSeries(UUID tenantId, String bucket) {
        String truncUnit = "week".equalsIgnoreCase(bucket) ? "week" : "day";
        String sql = """
                SELECT DATE_TRUNC(?, de.event_timestamp) AS period_start, COUNT(*) AS cnt
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                GROUP BY period_start
                ORDER BY period_start ASC
                """;
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new TimeSeriesPoint(
                        rs.getTimestamp("period_start").toInstant(),
                        rs.getLong("cnt")
                ),
                truncUnit,
                tenantId
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsSummaryResponse getSummary(UUID tenantId, int topZonesLimit) {
        int safeLimit = Math.max(1, Math.min(topZonesLimit, 50));

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM incidents WHERE tenant_id = ?",
                Long.class,
                tenantId
        );
        long totalIncidents = total != null ? total : 0L;

        Double avgAck = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(AVG(EXTRACT(EPOCH FROM (acknowledged_at - created_at))), 0.0)
                FROM incidents
                WHERE tenant_id = ? AND acknowledged_at IS NOT NULL
                """,
                Double.class,
                tenantId
        );

        Double fpRate = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN COUNT(*) = 0 THEN 0.0
                            ELSE COUNT(*) FILTER (WHERE status = 'FALSE_POSITIVE')::double precision / COUNT(*)
                       END
                FROM incidents
                WHERE tenant_id = ?
                """,
                Double.class,
                tenantId
        );

        return new AnalyticsSummaryResponse(
                totalIncidents,
                avgAck != null ? avgAck : 0.0,
                fpRate != null ? fpRate : 0.0,
                getByType(tenantId),
                getBySite(tenantId),
                getByCamera(tenantId),
                getTopRepeatingZones(tenantId, safeLimit)
        );
    }

    @Transactional(readOnly = true)
    public List<IncidentReportRow> getIncidentReportRows(UUID tenantId) {
        String sql = """
                SELECT i.id AS incident_id,
                       i.status,
                       de.type,
                       s.name AS site_name,
                       c.name AS camera_name,
                       de.zone_name,
                       de.confidence,
                       de.event_timestamp,
                       i.acknowledged_at,
                       i.false_positive_reason
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                JOIN cameras c ON c.id = de.camera_id AND c.tenant_id = i.tenant_id
                JOIN sites s ON s.id = c.site_id AND s.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                ORDER BY de.event_timestamp DESC
                """;
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> {
                    Timestamp ackTs = rs.getTimestamp("acknowledged_at");
                    return new IncidentReportRow(
                            UUID.fromString(rs.getString("incident_id")),
                            rs.getString("status"),
                            rs.getString("type"),
                            rs.getString("site_name"),
                            rs.getString("camera_name"),
                            rs.getString("zone_name"),
                            rs.getDouble("confidence"),
                            rs.getTimestamp("event_timestamp").toInstant(),
                            ackTs != null ? ackTs.toInstant() : null,
                            rs.getString("false_positive_reason")
                    );
                },
                tenantId
        );
    }

    private List<BreakdownCount> getByType(UUID tenantId) {
        String sql = """
                SELECT de.type AS key_val, de.type AS label_val, COUNT(*) AS cnt
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                GROUP BY de.type
                ORDER BY cnt DESC, de.type ASC
                """;
        return jdbcTemplate.query(sql, (rs, n) ->
                new BreakdownCount(rs.getString("key_val"), rs.getString("label_val"), rs.getLong("cnt")), tenantId);
    }

    private List<BreakdownCount> getBySite(UUID tenantId) {
        String sql = """
                SELECT s.id::text AS key_val, s.name AS label_val, COUNT(*) AS cnt
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                JOIN cameras c ON c.id = de.camera_id AND c.tenant_id = i.tenant_id
                JOIN sites s ON s.id = c.site_id AND s.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                GROUP BY s.id, s.name
                ORDER BY cnt DESC, s.name ASC
                """;
        return jdbcTemplate.query(sql, (rs, n) ->
                new BreakdownCount(rs.getString("key_val"), rs.getString("label_val"), rs.getLong("cnt")), tenantId);
    }

    private List<BreakdownCount> getByCamera(UUID tenantId) {
        String sql = """
                SELECT c.id::text AS key_val, c.name AS label_val, COUNT(*) AS cnt
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                JOIN cameras c ON c.id = de.camera_id AND c.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                GROUP BY c.id, c.name
                ORDER BY cnt DESC, c.name ASC
                """;
        return jdbcTemplate.query(sql, (rs, n) ->
                new BreakdownCount(rs.getString("key_val"), rs.getString("label_val"), rs.getLong("cnt")), tenantId);
    }

    private List<BreakdownCount> getTopRepeatingZones(UUID tenantId, int limit) {
        String sql = """
                SELECT de.zone_name AS key_val, de.zone_name AS label_val, COUNT(*) AS cnt
                FROM incidents i
                JOIN detection_events de ON de.id = i.event_id AND de.tenant_id = i.tenant_id
                WHERE i.tenant_id = ?
                GROUP BY de.zone_name
                ORDER BY cnt DESC, de.zone_name ASC
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, (rs, n) ->
                new BreakdownCount(rs.getString("key_val"), rs.getString("label_val"), rs.getLong("cnt")), tenantId, limit);
    }
}
