package edu.uec.utms.report;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Operational reports (API.md §12): JSON by default, CSV with
 * {@code ?format=csv} (UTF-8 BOM so Excel opens Arabic names correctly).
 */
@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAuthority('" + Permissions.REPORT_VIEW + "')")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/daily-boarding")
    public ResponseEntity<?> dailyBoarding(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "json") String format) {
        return respond("daily-boarding", format, () -> reports.dailyBoarding(date));
    }

    @GetMapping("/trips")
    public ResponseEntity<?> trips(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond("trips", format, () -> reports.trips(from, to));
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<?> subscriptions(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String routeCode,
            @RequestParam(defaultValue = "json") String format) {
        return respond("subscriptions", format, () -> reports.subscriptions(status, routeCode));
    }

    @GetMapping("/payments")
    public ResponseEntity<?> payments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond("payments", format, () -> reports.payments(from, to));
    }

    @GetMapping("/utilization")
    public ResponseEntity<?> utilization(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond("utilization", format, () -> reports.utilization(from, to));
    }

    @GetMapping("/no-shows")
    public ResponseEntity<?> noShows(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond("no-shows", format, () -> reports.noShows(from, to));
    }

    @GetMapping("/employee-usage")
    public ResponseEntity<?> employeeUsage(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "json") String format) {
        return respond("employee-usage", format, () -> reports.employeeUsage(from, to));
    }

    // ------------------------------------------------------------------ helpers

    private ResponseEntity<?> respond(String name, String format,
                                      Supplier<ReportService.ReportResult> supplier) {
        ReportService.ReportResult result = supplier.get();
        if ("csv".equalsIgnoreCase(format)) {
            byte[] body = ("\uFEFF" + toCsv(result.rows())).getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition
                            .attachment()
                            .filename(name + ".csv", StandardCharsets.UTF_8)
                            .build().toString())
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .body(body);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", result.rows());
        data.put("totals", result.totals());
        return ResponseEntity.ok(Envelope.ok(data));
    }

    static String toCsv(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return "\n";
        }
        List<String> headers = new ArrayList<>(rows.get(0).keySet());
        StringBuilder out = new StringBuilder();
        out.append(String.join(",", headers)).append("\n");
        for (Map<String, Object> row : rows) {
            List<String> cells = new ArrayList<>();
            for (String header : headers) {
                cells.add(escape(row.get(header)));
            }
            out.append(String.join(",", cells)).append("\n");
        }
        return out.toString();
    }

    private static String escape(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
