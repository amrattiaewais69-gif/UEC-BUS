package edu.uec.utms.report;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Operational reports over real tables ( JdbcTemplate aggregations — fast,
 * no entity-mapping overhead). All queries are parameterized; optional
 * filters are appended only when present (no null-parameter inference traps).
 */
@Service
public class ReportService {

    private final JdbcTemplate jdbc;

    public ReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ReportResult(List<Map<String, Object>> rows, Map<String, Object> totals) {}

    // ------------------------------------------------------- daily boarding
    public ReportResult dailyBoarding(LocalDate date) {
        LocalDate day = date != null ? date : LocalDate.now();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT t.id AS trip_id, r.route_code, b.bus_number,
                       t.direction, t.status,
                       SUM(CASE WHEN br.result = 'APPROVED' THEN 1 ELSE 0 END) AS approved,
                       SUM(CASE WHEN br.result = 'DENIED' THEN 1 ELSE 0 END) AS denied,
                       SUM(CASE WHEN br.result = 'APPROVED' AND br.student_id IS NOT NULL THEN 1 ELSE 0 END) AS students,
                       SUM(CASE WHEN br.result = 'APPROVED' AND br.employee_id IS NOT NULL THEN 1 ELSE 0 END) AS employees
                FROM trips t
                JOIN routes r ON r.id = t.route_id
                JOIN buses b ON b.id = t.bus_id
                LEFT JOIN boarding_records br ON br.trip_id = t.id
                WHERE t.trip_date = ?
                GROUP BY t.id, r.route_code, b.bus_number, t.direction, t.status, t.scheduled_start
                ORDER BY t.scheduled_start
                """, day);
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT SUM(CASE WHEN br.result = 'APPROVED' THEN 1 ELSE 0 END) AS approved,
                       SUM(CASE WHEN br.result = 'DENIED' THEN 1 ELSE 0 END) AS denied,
                       COUNT(DISTINCT CASE WHEN br.result = 'APPROVED' THEN br.student_id END) AS distinct_students
                FROM trips t
                LEFT JOIN boarding_records br ON br.trip_id = t.id
                WHERE t.trip_date = ?
                """, day);
        Map<String, Object> withDate = new LinkedHashMap<>(totals);
        withDate.put("date", day.toString());
        return new ReportResult(rows, withDate);
    }

    // ----------------------------------------------------------------- trips
    public ReportResult trips(LocalDate from, LocalDate to) {
        LocalDate[] range = range(from, to, 30);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT t.trip_date AS day, t.status, COUNT(*) AS trips
                FROM trips t
                WHERE t.trip_date BETWEEN ? AND ?
                GROUP BY t.trip_date, t.status
                ORDER BY t.trip_date, t.status
                """, range[0], range[1]);
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT COUNT(*) AS total,
                       SUM(CASE WHEN t.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed,
                       SUM(CASE WHEN t.status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled
                FROM trips t
                WHERE t.trip_date BETWEEN ? AND ?
                """, range[0], range[1]);
        long total = ((Number) totals.get("total")).longValue();
        long completed = ((Number) totals.get("completed")).longValue();
        Map<String, Object> withRate = new LinkedHashMap<>(totals);
        withRate.put("completion_rate", total == 0 ? null
                : Math.round((completed * 1000.0 / total)) / 10.0);
        withRate.put("from", range[0].toString());
        withRate.put("to", range[1].toString());
        return new ReportResult(rows, withRate);
    }

    // ---------------------------------------------------------- subscriptions
    public ReportResult subscriptions(String status, String routeCode) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.status, r.route_code, COUNT(*) AS count
                FROM subscriptions s
                JOIN routes r ON r.id = s.route_id
                WHERE 1 = 1
                """);
        List<Object> params = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append(" AND s.status = ?");
            params.add(status);
        }
        if (routeCode != null && !routeCode.isBlank()) {
            sql.append(" AND r.route_code = ?");
            params.add(routeCode);
        }
        sql.append(" GROUP BY s.status, r.route_code ORDER BY s.status, r.route_code");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        long total = rows.stream().mapToLong(r -> ((Number) r.get("count")).longValue()).sum();
        return new ReportResult(rows, Map.of("total", total));
    }

    // --------------------------------------------------------------- payments
    public ReportResult payments(LocalDate from, LocalDate to) {
        LocalDate[] range = range(from, to, 30);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.status, COUNT(*) AS count,
                       COALESCE(SUM(p.amount), 0) AS total_amount
                FROM payments p
                WHERE DATE(p.created_at) BETWEEN ? AND ?
                GROUP BY p.status
                ORDER BY p.status
                """, range[0], range[1]);
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT COALESCE(SUM(CASE WHEN p.status = 'PAID' THEN p.amount ELSE 0 END), 0) AS collected,
                       SUM(CASE WHEN p.status = 'PAID' THEN 1 ELSE 0 END) AS paid_count,
                       COUNT(*) AS total_count
                FROM payments p
                WHERE DATE(p.created_at) BETWEEN ? AND ?
                """, range[0], range[1]);
        Map<String, Object> withRange = new LinkedHashMap<>(totals);
        withRange.put("from", range[0].toString());
        withRange.put("to", range[1].toString());
        return new ReportResult(rows, withRange);
    }

    // ------------------------------------------------------------- utilization
    public ReportResult utilization(LocalDate from, LocalDate to) {
        LocalDate[] range = range(from, to, 30);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.route_code,
                       COUNT(DISTINCT t.id) AS trips,
                       COALESCE(SUM(b.capacity), 0) AS seats_offered,
                       COALESCE(SUM(t.passenger_count), 0) AS boarded
                FROM trips t
                JOIN routes r ON r.id = t.route_id
                JOIN buses b ON b.id = t.bus_id
                WHERE t.trip_date BETWEEN ? AND ?
                  AND t.status NOT IN ('CANCELLED', 'SCHEDULED')
                GROUP BY r.route_code
                ORDER BY r.route_code
                """, range[0], range[1]);
        List<Map<String, Object>> withFactor = new ArrayList<>();
        long seats = 0, boarded = 0;
        for (Map<String, Object> row : rows) {
            long s = ((Number) row.get("seats_offered")).longValue();
            long bd = ((Number) row.get("boarded")).longValue();
            seats += s;
            boarded += bd;
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.put("load_factor", s == 0 ? null : Math.round(bd * 1000.0 / s) / 10.0);
            withFactor.add(copy);
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("seats_offered", seats);
        totals.put("boarded", boarded);
        totals.put("load_factor", seats == 0 ? null : Math.round(boarded * 1000.0 / seats) / 10.0);
        totals.put("from", range[0].toString());
        totals.put("to", range[1].toString());
        return new ReportResult(withFactor, totals);
    }

    // --------------------------------------------------------------- no-shows
    public ReportResult noShows(LocalDate from, LocalDate to) {
        LocalDate[] range = range(from, to, 30);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT t.trip_date AS service_date, s.student_number, s.full_name AS student_name,
                       r.route_code, f.flagged_at
                FROM no_show_flags f
                JOIN students s ON s.id = f.student_id
                JOIN trips t ON t.id = f.trip_id
                JOIN routes r ON r.id = t.route_id
                WHERE t.trip_date BETWEEN ? AND ?
                ORDER BY t.trip_date DESC, s.full_name
                """, range[0], range[1]);
        Map<String, Object> totals = Map.of(
                "count", rows.size(),
                "from", range[0].toString(),
                "to", range[1].toString());
        return new ReportResult(rows, totals);
    }

    // ---------------------------------------------------------- employee usage
    public ReportResult employeeUsage(LocalDate from, LocalDate to) {
        LocalDate[] range = range(from, to, 30);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT t.trip_date AS service_date, e.employee_number, e.full_name AS employee_name,
                       COUNT(*) AS trips_taken
                FROM boarding_records br
                JOIN trips t ON t.id = br.trip_id
                JOIN employees e ON e.id = br.employee_id
                WHERE br.result = 'APPROVED' AND br.employee_id IS NOT NULL
                  AND t.trip_date BETWEEN ? AND ?
                GROUP BY t.trip_date, e.employee_number, e.full_name
                ORDER BY t.trip_date DESC, e.full_name
                """, range[0], range[1]);
        long rides = rows.stream().mapToLong(r -> ((Number) r.get("trips_taken")).longValue()).sum();
        Map<String, Object> totals = Map.of(
                "rides", rides,
                "from", range[0].toString(),
                "to", range[1].toString());
        return new ReportResult(rows, totals);
    }

    // ------------------------------------------------------------------ helpers
    private LocalDate[] range(LocalDate from, LocalDate to, int defaultDays) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(defaultDays);
        return new LocalDate[]{start, end};
    }
}
