package com.safesphere.analytics;

import com.safesphere.analytics.dto.IncidentReportRow;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Exports tenant-scoped incident reports as RFC-4180 CSV or a minimal PDF 1.4 document
 * using only JDK standard libraries.
 */
@Component
public class IncidentReportExporter {

    public byte[] toCsv(List<IncidentReportRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("incident_id,status,type,site,camera,zone,confidence,event_timestamp,acknowledged_at,false_positive_reason\n");
        for (IncidentReportRow r : rows) {
            sb.append(csv(r.incidentId())).append(',')
                    .append(csv(r.status())).append(',')
                    .append(csv(r.type())).append(',')
                    .append(csv(r.siteName())).append(',')
                    .append(csv(r.cameraName())).append(',')
                    .append(csv(r.zoneName())).append(',')
                    .append(r.confidence()).append(',')
                    .append(csv(r.eventTimestamp())).append(',')
                    .append(csv(r.acknowledgedAt())).append(',')
                    .append(csv(r.falsePositiveReason()))
                    .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] toPdf(List<IncidentReportRow> rows) {
        List<String> lines = new ArrayList<>();
        lines.add("SafeSphere AI - Incident Report (Advisory Layer)");
        lines.add("Total incidents: " + rows.size());
        lines.add("----------------------------------------------------------------------");
        int limit = Math.min(rows.size(), 45);
        for (int i = 0; i < limit; i++) {
            IncidentReportRow r = rows.get(i);
            lines.add(String.format("%s | %s | %s | %s | %s",
                    r.eventTimestamp(),
                    r.status(),
                    r.type(),
                    r.siteName(),
                    r.zoneName()));
        }
        if (rows.size() > limit) {
            lines.add("... (" + (rows.size() - limit) + " more rows omitted; use CSV export for full data)");
        }
        return buildSinglePagePdf(lines);
    }

    private String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private byte[] buildSinglePagePdf(List<String> lines) {
        StringBuilder content = new StringBuilder();
        content.append("BT\n/F1 10 Tf\n40 760 Td\n14 TL\n");
        for (String line : lines) {
            content.append("(").append(escapePdfText(line)).append(") Tj\nT*\n");
        }
        content.append("ET\n");
        byte[] streamBytes = content.toString().getBytes(StandardCharsets.US_ASCII);

        List<byte[]> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII),
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>".getBytes(StandardCharsets.US_ASCII),
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>".getBytes(StandardCharsets.US_ASCII),
                buildStreamObject(streamBytes),
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII)
        );

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");

        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            writeAscii(out, (i + 1) + " 0 obj\n");
            out.writeBytes(objects.get(i));
            writeAscii(out, "\nendobj\n");
        }

        int xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + (objects.size() + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (Integer off : offsets) {
            writeAscii(out, String.format("%010d 00000 n \n", off));
        }
        writeAscii(out, "trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private byte[] buildStreamObject(byte[] streamBytes) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        writeAscii(buf, "<< /Length " + streamBytes.length + " >>\nstream\n");
        buf.writeBytes(streamBytes);
        writeAscii(buf, "endstream");
        return buf.toByteArray();
    }

    private String escapePdfText(String text) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c == '\\' || c == '(' || c == ')') {
                sb.append('\\').append(c);
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private void writeAscii(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
    }
}
