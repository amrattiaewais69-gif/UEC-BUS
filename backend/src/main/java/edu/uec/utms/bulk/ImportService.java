package edu.uec.utms.bulk;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.DepartmentRepository;
import edu.uec.utms.directory.DirectoryDtos;
import edu.uec.utms.directory.DirectoryService;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.FacultyRepository;
import edu.uec.utms.fleet.BusService;
import edu.uec.utms.fleet.BusStatus;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteService;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * CSV bulk import with validation preview (spec Phase 4): preview parses and
 * validates everything WITHOUT writing; commit persists valid rows one by one
 * (duplicates and bad rows are skipped with reasons, never fatal).
 * Imported student/employee profiles carry no login — owners self-register
 * with the same email and auto-link (or an admin creates the account).
 */
@Service
public class ImportService {

    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final int MAX_ROWS = 2000;

    private final DirectoryService directoryService;
    private final FacultyRepository facultyRepository;
    private final DepartmentRepository departmentRepository;
    private final DriverRepository driverRepository;
    private final BusService busService;
    private final RouteService routeService;
    private final AuditService auditService;
    private final edu.uec.utms.directory.StudentRepository studentRepository;
    private final edu.uec.utms.directory.EmployeeRepository employeeRepository;
    private final edu.uec.utms.fleet.BusRepository busRepository;
    private final edu.uec.utms.routing.RouteRepository routeRepository;

    public ImportService(DirectoryService directoryService,
                         FacultyRepository facultyRepository,
                         DepartmentRepository departmentRepository,
                         DriverRepository driverRepository,
                         BusService busService,
                         RouteService routeService,
                         AuditService auditService,
                         edu.uec.utms.directory.StudentRepository studentRepository,
                         edu.uec.utms.directory.EmployeeRepository employeeRepository,
                         edu.uec.utms.fleet.BusRepository busRepository,
                         edu.uec.utms.routing.RouteRepository routeRepository) {
        this.directoryService = directoryService;
        this.facultyRepository = facultyRepository;
        this.departmentRepository = departmentRepository;
        this.driverRepository = driverRepository;
        this.busService = busService;
        this.routeService = routeService;
        this.auditService = auditService;
        this.studentRepository = studentRepository;
        this.employeeRepository = employeeRepository;
        this.busRepository = busRepository;
        this.routeRepository = routeRepository;
    }

    public record RowError(String field, String message) {}
    public record RowPreview(int line, Map<String, String> data, boolean valid,
                             List<RowError> errors) {}
    public record PreviewResult(String type, int total, int valid, int invalid,
                                List<String> columns, List<RowPreview> rows) {}
    public record CommitResult(String type, int created, int skipped,
                               List<Map<String, Object>> errors) {}

    public PreviewResult previewStudents(MultipartFile file) {
        return preview("students", file, this::validateStudent);
    }

    public CommitResult commitStudents(MultipartFile file) {
        return commit("students", file, this::validateStudent, this::createStudent);
    }

    public PreviewResult previewEmployees(MultipartFile file) {
        return preview("employees", file, this::validateEmployee);
    }

    public CommitResult commitEmployees(MultipartFile file) {
        return commit("employees", file, this::validateEmployee, this::createEmployee);
    }

    public PreviewResult previewBuses(MultipartFile file) {
        return preview("buses", file, this::validateBus);
    }

    public CommitResult commitBuses(MultipartFile file) {
        return commit("buses", file, this::validateBus, this::createBus);
    }

    public PreviewResult previewRoutes(MultipartFile file) {
        return preview("routes", file, this::validateRoute);
    }

    public CommitResult commitRoutes(MultipartFile file) {
        return commit("routes", file, this::validateRoute, this::createRoute);
    }

    // ------------------------------------------------------------------ engine

    private interface Validator {
        List<RowError> validate(Map<String, String> row, FileScope scope);
    }

    private interface Creator {
        void create(Map<String, String> row) throws ApiException;
    }

    /** Per-file caches so code→id lookups and intra-file duplicates are cheap. */
    private static final class FileScope {
        final Set<String> seenNumbers = new HashSet<>();
        final Set<String> seenEmails = new HashSet<>();
        final Map<String, UUID> facultyIds = new HashMap<>();
        final Map<String, UUID> departmentIds = new HashMap<>();
        final Map<String, UUID> driverIds = new HashMap<>();
    }

    private List<ParsedRow> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Upload a non-empty CSV file.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "CSV must be 2 MB or smaller.");
        }
        try (CSVParser parser = CSVFormat.DEFAULT.builder()
                .setIgnoreSurroundingSpaces(true)
                .setIgnoreEmptyLines(true)
                .build()
                .parse(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            List<String> columns = null;
            List<ParsedRow> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                if (columns == null) {
                    columns = new ArrayList<>();
                    for (int i = 0; i < record.size(); i++) {
                        String name = record.get(i);
                        columns.add(name != null ? name.trim() : "");
                    }
                    if (columns.stream().allMatch(String::isBlank)) {
                        throw new ApiException(ErrorCode.VALIDATION_FAILED,
                                "CSV must have a header row.");
                    }
                    continue;
                }
                if (rows.size() >= MAX_ROWS) {
                    throw new ApiException(ErrorCode.VALIDATION_FAILED,
                            "CSV must have at most " + MAX_ROWS + " data rows.");
                }
                Map<String, String> data = new LinkedHashMap<>();
                for (int i = 0; i < columns.size(); i++) {
                    String value = i < record.size() ? record.get(i) : null;
                    data.put(columns.get(i), value != null ? value.trim() : null);
                }
                rows.add(new ParsedRow((int) record.getRecordNumber(), data, columns));
            }
            if (rows.isEmpty()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "CSV has a header but no data rows.");
            }
            return rows;
        } catch (IOException e) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST, "Could not read the CSV file.");
        }
    }

    private record ParsedRow(int line, Map<String, String> data, List<String> columns) {}

    private PreviewResult preview(String type, MultipartFile file, Validator validator) {
        List<ParsedRow> parsed = parse(file);
        FileScope scope = new FileScope();
        List<RowPreview> rows = new ArrayList<>();
        int valid = 0;
        for (ParsedRow row : parsed) {
            List<RowError> errors = validator.validate(row.data(), scope);
            if (errors.isEmpty()) {
                valid++;
            }
            rows.add(new RowPreview(row.line(), row.data(), errors.isEmpty(), errors));
        }
        List<String> columns = parsed.isEmpty() ? List.of() : parsed.get(0).columns();
        return new PreviewResult(type, parsed.size(), valid, parsed.size() - valid,
                columns, rows);
    }

    private CommitResult commit(String type, MultipartFile file, Validator validator,
                                Creator creator) {
        List<ParsedRow> parsed = parse(file);
        FileScope scope = new FileScope();
        int created = 0;
        List<Map<String, Object>> errors = new ArrayList<>();
        for (ParsedRow row : parsed) {
            List<RowError> problems = validator.validate(row.data(), scope);
            if (!problems.isEmpty()) {
                errors.add(Map.of("line", row.line(), "errors", problems));
                continue;
            }
            try {
                creator.create(row.data());
                created++;
            } catch (ApiException e) {
                errors.add(Map.of("line", row.line(), "message", e.getMessage()));
            }
        }
        auditService.record(AuditAction.DATA_IMPORT, "Import", type,
                null, Map.of("created", created, "skipped", errors.size()));
        return new CommitResult(type, created, errors.size(), errors);
    }

    // ------------------------------------------------------------------ shared

    private static String get(Map<String, String> row, String... names) {
        for (String name : names) {
            for (Map.Entry<String, String> entry : row.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static List<RowError> require(Map<String, String> row, String field, int max) {
        List<RowError> errors = new ArrayList<>();
        String value = get(row, field);
        if (blank(value)) {
            errors.add(new RowError(field, "required"));
        } else if (value.length() > max) {
            errors.add(new RowError(field, "must be " + max + " characters or fewer"));
        }
        return errors;
    }

    private static Boolean parseActive(String value) {
        if (blank(value)) {
            return true;
        }
        return switch (value.trim().toLowerCase()) {
            case "true", "1", "yes", "y" -> true;
            case "false", "0", "no", "n" -> false;
            default -> null;
        };
    }

    private static boolean validEmail(String value) {
        return value != null && value.contains("@") && value.length() <= 255
                && value.indexOf('@') > 0 && value.indexOf('@') == value.lastIndexOf('@');
    }

    // ------------------------------------------------------------------ students

    private List<RowError> validateStudent(Map<String, String> row, FileScope scope) {
        List<RowError> errors = new ArrayList<>();
        errors.addAll(require(row, "studentNumber", 32));
        errors.addAll(require(row, "fullName", 255));
        errors.addAll(require(row, "facultyCode", 32));
        errors.addAll(require(row, "email", 255));
        String email = get(row, "email");
        if (!blank(email) && !validEmail(email)) {
            errors.add(new RowError("email", "must be a valid email address"));
        }
        String mobile = get(row, "mobile");
        if (!blank(mobile) && mobile.length() > 32) {
            errors.add(new RowError("mobile", "must be 32 characters or fewer"));
        }
        String active = get(row, "active");
        if (!blank(active) && parseActive(active) == null) {
            errors.add(new RowError("active", "must be true or false"));
        }
        String number = get(row, "studentNumber");
        if (!blank(number)) {
            String key = number.toLowerCase();
            if (!scope.seenNumbers.add(key)) {
                errors.add(new RowError("studentNumber", "duplicated in this file"));
            } else if (studentRepo().existsByStudentNumberIgnoreCase(number)) {
                errors.add(new RowError("studentNumber", "already exists"));
            }
        }
        if (!blank(email)) {
            String key = email.toLowerCase();
            if (!scope.seenEmails.add(key)) {
                errors.add(new RowError("email", "duplicated in this file"));
            } else if (studentRepo().existsByEmailIgnoreCase(email)) {
                errors.add(new RowError("email", "already exists"));
            }
        }
        String facultyCode = get(row, "facultyCode");
        if (!blank(facultyCode) && resolveFaculty(facultyCode, scope) == null) {
            errors.add(new RowError("facultyCode", "unknown faculty code"));
        }
        return errors;
    }

    private void createStudent(Map<String, String> row) {
        UUID facultyId = resolveFaculty(get(row, "facultyCode"), new FileScope());
        directoryService.createStudent(new DirectoryDtos.StudentRequest(
                get(row, "studentNumber"), get(row, "fullName"), facultyId,
                blank(get(row, "mobile")) ? null : get(row, "mobile"),
                get(row, "email"), parseActive(get(row, "active")), null));
    }

    // ------------------------------------------------------------------ employees

    private List<RowError> validateEmployee(Map<String, String> row, FileScope scope) {
        List<RowError> errors = new ArrayList<>();
        errors.addAll(require(row, "employeeNumber", 32));
        errors.addAll(require(row, "fullName", 255));
        errors.addAll(require(row, "departmentCode", 32));
        errors.addAll(require(row, "email", 255));
        String email = get(row, "email");
        if (!blank(email) && !validEmail(email)) {
            errors.add(new RowError("email", "must be a valid email address"));
        }
        String number = get(row, "employeeNumber");
        if (!blank(number)) {
            String key = number.toLowerCase();
            if (!scope.seenNumbers.add(key)) {
                errors.add(new RowError("employeeNumber", "duplicated in this file"));
            } else if (employeeRepo().existsByEmployeeNumberIgnoreCase(number)) {
                errors.add(new RowError("employeeNumber", "already exists"));
            }
        }
        if (!blank(email)) {
            String key = email.toLowerCase();
            if (!scope.seenEmails.add(key)) {
                errors.add(new RowError("email", "duplicated in this file"));
            } else if (employeeRepo().existsByEmailIgnoreCase(email)) {
                errors.add(new RowError("email", "already exists"));
            }
        }
        String departmentCode = get(row, "departmentCode");
        if (!blank(departmentCode) && resolveDepartment(departmentCode, scope) == null) {
            errors.add(new RowError("departmentCode", "unknown department code"));
        }
        String eligible = get(row, "transportEligible");
        if (!blank(eligible) && parseActive(eligible) == null) {
            errors.add(new RowError("transportEligible", "must be true or false"));
        }
        return errors;
    }

    private void createEmployee(Map<String, String> row) {
        UUID departmentId = resolveDepartment(get(row, "departmentCode"), new FileScope());
        directoryService.createEmployee(new DirectoryDtos.EmployeeRequest(
                get(row, "employeeNumber"), get(row, "fullName"), departmentId,
                blank(get(row, "mobile")) ? null : get(row, "mobile"),
                get(row, "email"), Boolean.TRUE.equals(parseActive(get(row, "transportEligible"))),
                parseActive(get(row, "active")), null));
    }

    // ------------------------------------------------------------------ buses

    private List<RowError> validateBus(Map<String, String> row, FileScope scope) {
        List<RowError> errors = new ArrayList<>();
        errors.addAll(require(row, "busNumber", 32));
        String number = get(row, "busNumber");
        if (!blank(number)) {
            String key = number.toLowerCase();
            if (!scope.seenNumbers.add(key)) {
                errors.add(new RowError("busNumber", "duplicated in this file"));
            } else if (busRepo().existsByBusNumberIgnoreCase(number)) {
                errors.add(new RowError("busNumber", "already exists"));
            }
        }
        String capacity = get(row, "capacity");
        if (blank(capacity)) {
            errors.add(new RowError("capacity", "required"));
        } else {
            try {
                int seats = Integer.parseInt(capacity.trim());
                if (seats < 1 || seats > 200) {
                    errors.add(new RowError("capacity", "must be between 1 and 200"));
                }
            } catch (NumberFormatException e) {
                errors.add(new RowError("capacity", "must be a whole number"));
            }
        }
        String driverNumber = get(row, "driverNumber");
        if (!blank(driverNumber) && resolveDriver(driverNumber, scope) == null) {
            errors.add(new RowError("driverNumber", "unknown driver number"));
        }
        return errors;
    }

    private void createBus(Map<String, String> row) {
        String driverNumber = get(row, "driverNumber");
        busService.create(new BusService.BusRequest(
                get(row, "busNumber"),
                blank(get(row, "plateNumber")) ? null : get(row, "plateNumber"),
                Integer.parseInt(get(row, "capacity").trim()),
                BusStatus.AVAILABLE,
                blank(driverNumber) ? null : resolveDriver(driverNumber, new FileScope()),
                null,
                blank(get(row, "gpsDeviceId")) ? null : get(row, "gpsDeviceId"),
                parseActive(get(row, "active"))));
    }

    // ------------------------------------------------------------------ routes

    private List<RowError> validateRoute(Map<String, String> row, FileScope scope) {
        List<RowError> errors = new ArrayList<>();
        errors.addAll(require(row, "routeCode", 32));
        errors.addAll(require(row, "routeName", 128));
        errors.addAll(require(row, "origin", 255));
        errors.addAll(require(row, "destination", 255));
        String code = get(row, "routeCode");
        if (!blank(code)) {
            String key = code.toLowerCase();
            if (!scope.seenNumbers.add(key)) {
                errors.add(new RowError("routeCode", "duplicated in this file"));
            } else if (routeRepo().existsByRouteCodeIgnoreCase(code)) {
                errors.add(new RowError("routeCode", "already exists"));
            }
        }
        String arrivalTime = get(row, "arrivalTime");
        if (blank(arrivalTime)) {
            errors.add(new RowError("arrivalTime", "required (HH:mm)"));
        } else {
            try {
                LocalTime.parse(arrivalTime.trim());
            } catch (DateTimeParseException e) {
                errors.add(new RowError("arrivalTime", "must be HH:mm"));
            }
        }
        String duration = get(row, "durationMinutes");
        if (blank(duration)) {
            errors.add(new RowError("durationMinutes", "required"));
        } else {
            try {
                int minutes = Integer.parseInt(duration.trim());
                if (minutes < 5 || minutes > 600) {
                    errors.add(new RowError("durationMinutes", "must be between 5 and 600"));
                }
            } catch (NumberFormatException e) {
                errors.add(new RowError("durationMinutes", "must be a whole number"));
            }
        }
        String direction = get(row, "direction");
        if (!blank(direction)) {
            try {
                RouteDirection.valueOf(direction.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                errors.add(new RowError("direction",
                        "must be MORNING_TO_UNIVERSITY, RETURN_FROM_UNIVERSITY or BIDIRECTIONAL"));
            }
        }
        return errors;
    }

    private void createRoute(Map<String, String> row) {
        String direction = get(row, "direction");
        routeService.create(new RouteService.RouteRequest(
                get(row, "routeCode"), get(row, "routeName"),
                blank(get(row, "description")) ? null : get(row, "description"),
                get(row, "origin"), get(row, "destination"),
                get(row, "arrivalTime").trim(),
                Integer.parseInt(get(row, "durationMinutes").trim()),
                blank(direction) ? RouteDirection.BIDIRECTIONAL
                        : RouteDirection.valueOf(direction.trim().toUpperCase()),
                parseActive(get(row, "active"))));
    }

    // ------------------------------------------------------------------ lookups

    private UUID resolveFaculty(String code, FileScope scope) {
        if (blank(code)) {
            return null;
        }
        return scope.facultyIds.computeIfAbsent(code.trim().toLowerCase(),
                key -> facultyRepository.findByCodeIgnoreCase(code.trim())
                        .map(f -> f.getId()).orElse(null));
    }

    private UUID resolveDepartment(String code, FileScope scope) {
        if (blank(code)) {
            return null;
        }
        return scope.departmentIds.computeIfAbsent(code.trim().toLowerCase(),
                key -> departmentRepository.findByCodeIgnoreCase(code.trim())
                        .map(d -> d.getId()).orElse(null));
    }

    private UUID resolveDriver(String number, FileScope scope) {
        if (blank(number)) {
            return null;
        }
        return scope.driverIds.computeIfAbsent(number.trim().toLowerCase(),
                key -> driverRepository.findByDriverNumberIgnoreCase(number.trim())
                        .map(d -> d.getId()).orElse(null));
    }

    // Repository accessors (kept behind methods to keep the validator code short)
    private edu.uec.utms.directory.StudentRepository studentRepo() {
        return studentRepository;
    }

    private edu.uec.utms.directory.EmployeeRepository employeeRepo() {
        return employeeRepository;
    }

    private edu.uec.utms.fleet.BusRepository busRepo() {
        return busRepository;
    }

    private edu.uec.utms.routing.RouteRepository routeRepo() {
        return routeRepository;
    }
}
