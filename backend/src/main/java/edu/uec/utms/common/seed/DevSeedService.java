package edu.uec.utms.common.seed;

import edu.uec.utms.directory.Department;
import edu.uec.utms.directory.DepartmentRepository;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.Employee;
import edu.uec.utms.directory.EmployeeRepository;
import edu.uec.utms.directory.Faculty;
import edu.uec.utms.directory.FacultyRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.fleet.BusStatus;
import edu.uec.utms.identity.Permission;
import edu.uec.utms.identity.PermissionRepository;
import edu.uec.utms.identity.Role;
import edu.uec.utms.identity.RoleRepository;
import edu.uec.utms.identity.User;
import edu.uec.utms.identity.UserRepository;
import edu.uec.utms.platform.SystemSetting;
import edu.uec.utms.platform.SystemSettingRepository;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteAssignment;
import edu.uec.utms.routing.RouteAssignmentRepository;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.security.Permissions;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Idempotent dev seed (README "Default development accounts"). Runs only when
 * {@code app.dev-seed.enabled=true} (the {@code dev} profile), never in prod:
 * production seeding stays a deliberate, out-of-band DBA task.
 *
 * <p>Every block is guarded by a natural key (email, code, number, name), so
 * restarts never duplicate rows; role → permission sets are re-synced on every
 * run so the matrix below stays authoritative for the 9 seeded roles.</p>
 */
@Component
public class DevSeedService {

    private static final Logger log = LoggerFactory.getLogger(DevSeedService.class);

    /** Documented dev password (README "Default development accounts"). */
    public static final String DEV_PASSWORD = "Dev!Pass123";

    // ------------------------------------------------------- roles (ARCHITECTURE §5)
    static final String SUPER_ADMIN = "SUPER_ADMIN";
    static final String TRANSPORT_MANAGER = "TRANSPORT_MANAGER";
    static final String TRANSPORT_SUPERVISOR = "TRANSPORT_SUPERVISOR";
    static final String ACCOUNTING = "ACCOUNTING";
    static final String DRIVER = "DRIVER";
    static final String BUS_SUPERVISOR = "BUS_SUPERVISOR";
    static final String STUDENT = "STUDENT";
    static final String EMPLOYEE = "EMPLOYEE";
    static final String ICT_ADMIN = "ICT_ADMIN";

    /** Role → permission codes (ARCHITECTURE.md §5 matrix + pragmatic read access). */
    private static final Map<String, String[]> ROLE_PERMISSIONS = new LinkedHashMap<>();

    static {
        ROLE_PERMISSIONS.put(SUPER_ADMIN, Permissions.ALL);
        ROLE_PERMISSIONS.put(TRANSPORT_MANAGER, new String[]{
                Permissions.ROUTE_MANAGE, Permissions.BUS_MANAGE, Permissions.DRIVER_MANAGE,
                Permissions.DIRECTORY_MANAGE,
                Permissions.APPLICATION_REVIEW, Permissions.SUBSCRIPTION_MANAGE,
                Permissions.STUDENT_MANAGE, Permissions.EMPLOYEE_MANAGE,
                Permissions.PAYMENT_VIEW, Permissions.PAYMENT_CONFIRM,
                Permissions.TRIP_MANAGE, Permissions.TRIP_MONITOR, Permissions.TRIP_OPERATE,
                Permissions.WAITING_LIST_MANAGE, Permissions.QR_MANAGE, Permissions.BOARDING_SCAN,
                Permissions.REPORT_VIEW,
                Permissions.STUDENT_VIEW, Permissions.DASHBOARD_VIEW});
        ROLE_PERMISSIONS.put(TRANSPORT_SUPERVISOR, new String[]{
                Permissions.APPLICATION_REVIEW, Permissions.SUBSCRIPTION_MANAGE,
                Permissions.STUDENT_MANAGE, Permissions.EMPLOYEE_MANAGE,
                Permissions.TRIP_MONITOR, Permissions.TRIP_OPERATE, Permissions.BOARDING_SCAN,
                Permissions.REPORT_VIEW,
                Permissions.STUDENT_VIEW, Permissions.DASHBOARD_VIEW});
        ROLE_PERMISSIONS.put(ACCOUNTING, new String[]{
                Permissions.PAYMENT_VIEW, Permissions.PAYMENT_CONFIRM,
                Permissions.STUDENT_VIEW, Permissions.DASHBOARD_VIEW});
        // Driver/supervisor operate trips for their own vehicles only; data scoping
        // is enforced in services, not by extra permission codes.
        ROLE_PERMISSIONS.put(DRIVER, new String[]{
                Permissions.TRIP_OPERATE, Permissions.BOARDING_SCAN});
        ROLE_PERMISSIONS.put(BUS_SUPERVISOR, new String[]{
                Permissions.TRIP_MONITOR, Permissions.TRIP_OPERATE,
                Permissions.BOARDING_SCAN, Permissions.REPORT_VIEW,
                Permissions.DASHBOARD_VIEW});
        ROLE_PERMISSIONS.put(STUDENT, new String[]{});
        ROLE_PERMISSIONS.put(EMPLOYEE, new String[]{});
        ROLE_PERMISSIONS.put(ICT_ADMIN, new String[]{
                Permissions.USER_MANAGE, Permissions.AUDIT_VIEW, Permissions.SETTINGS_MANAGE,
                Permissions.STUDENT_VIEW, Permissions.DASHBOARD_VIEW});
    }

    private static final Map<String, String> ROLE_DESCRIPTIONS = Map.of(
            SUPER_ADMIN, "Full system administrator",
            TRANSPORT_MANAGER, "Manages routes, fleet, applications, subscriptions and payments",
            TRANSPORT_SUPERVISOR, "Reviews applications, manages subscriptions, monitors trips",
            ACCOUNTING, "Verifies payments and views financial queues",
            DRIVER, "Operates assigned trips (start / scan / end)",
            BUS_SUPERVISOR, "Supervises boarding on assigned trips",
            STUDENT, "Self-service transportation portal",
            EMPLOYEE, "Self-service transportation portal",
            ICT_ADMIN, "User administration, settings and audit");

    private static final Map<String, String> PERMISSION_DESCRIPTIONS = Map.ofEntries(
            Map.entry(Permissions.USER_MANAGE, "Create, update and deactivate user accounts"),
            Map.entry(Permissions.DIRECTORY_MANAGE, "Manage faculties and departments"),
            Map.entry(Permissions.STUDENT_VIEW, "View the student directory"),
            Map.entry(Permissions.STUDENT_MANAGE, "Create and update student records"),
            Map.entry(Permissions.EMPLOYEE_MANAGE, "Create and update employee records"),
            Map.entry(Permissions.DRIVER_MANAGE, "Create and update driver records"),
            Map.entry(Permissions.BUS_MANAGE, "Manage buses and fleet status"),
            Map.entry(Permissions.ROUTE_MANAGE, "Manage routes, stops and assignments"),
            Map.entry(Permissions.TRIP_MANAGE, "Create and cancel trips"),
            Map.entry(Permissions.TRIP_MONITOR, "Monitor trips and passengers"),
            Map.entry(Permissions.TRIP_OPERATE, "Start, scan and end assigned trips"),
            Map.entry(Permissions.APPLICATION_REVIEW, "Approve or reject transportation applications"),
            Map.entry(Permissions.SUBSCRIPTION_MANAGE, "Assign buses/pickups and change statuses"),
            Map.entry(Permissions.PAYMENT_VIEW, "View payment records"),
            Map.entry(Permissions.PAYMENT_CONFIRM, "Confirm or reject manual payments"),
            Map.entry(Permissions.WAITING_LIST_MANAGE, "Manage the waiting list (Phase 2)"),
            Map.entry(Permissions.QR_MANAGE, "Issue and revoke QR credentials (Phase 2)"),
            Map.entry(Permissions.BOARDING_SCAN, "Scan boarding codes (Phase 2)"),
            Map.entry(Permissions.REPORT_VIEW, "View reports (Phase 2)"),
            Map.entry(Permissions.AUDIT_VIEW, "Read the audit log"),
            Map.entry(Permissions.SETTINGS_MANAGE, "Change system settings"),
            Map.entry(Permissions.DASHBOARD_VIEW, "View dashboard summaries"));

    private record UserSeed(String email, String displayName, String role) {}

    private static final List<UserSeed> USER_SEEDS = List.of(
            new UserSeed("admin@utms.local", "System Administrator", SUPER_ADMIN),
            new UserSeed("transport@utms.local", "Transport Manager", TRANSPORT_MANAGER),
            new UserSeed("accounting@utms.local", "Finance Officer", ACCOUNTING),
            new UserSeed("driver@utms.local", "Sami Kamal", DRIVER),
            new UserSeed("supervisor@utms.local", "Bus Supervisor", BUS_SUPERVISOR),
            new UserSeed("student1@utms.local", "Ahmed El-Sayed", STUDENT),
            new UserSeed("employee1@utms.local", "Mona Hassan", EMPLOYEE),
            new UserSeed("ict@utms.local", "ICT Administrator", ICT_ADMIN));

    // ------------------------------------------------------------ repositories
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final FacultyRepository facultyRepository;
    private final DepartmentRepository departmentRepository;
    private final StudentRepository studentRepository;
    private final EmployeeRepository employeeRepository;
    private final DriverRepository driverRepository;
    private final BusRepository busRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final RouteAssignmentRepository routeAssignmentRepository;
    private final SubscriptionPeriodRepository periodRepository;
    private final SystemSettingRepository settingRepository;
    private final PasswordEncoder passwordEncoder;

    public DevSeedService(PermissionRepository permissionRepository,
                          RoleRepository roleRepository,
                          UserRepository userRepository,
                          FacultyRepository facultyRepository,
                          DepartmentRepository departmentRepository,
                          StudentRepository studentRepository,
                          EmployeeRepository employeeRepository,
                          DriverRepository driverRepository,
                          BusRepository busRepository,
                          RouteRepository routeRepository,
                          RouteStopRepository routeStopRepository,
                          RouteAssignmentRepository routeAssignmentRepository,
                          SubscriptionPeriodRepository periodRepository,
                          SystemSettingRepository settingRepository,
                          PasswordEncoder passwordEncoder) {
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.facultyRepository = facultyRepository;
        this.departmentRepository = departmentRepository;
        this.studentRepository = studentRepository;
        this.employeeRepository = employeeRepository;
        this.driverRepository = driverRepository;
        this.busRepository = busRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.routeAssignmentRepository = routeAssignmentRepository;
        this.periodRepository = periodRepository;
        this.settingRepository = settingRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // ------------------------------------------------------------------ seed
    /**
     * Ensures the permission + role catalog only (no users, no demo data).
     * Safe for production bootstrap: fully idempotent, re-syncs role grants.
     */
    @Transactional
    public void ensureRolesAndPermissions() {
        ensureRoles(ensurePermissions());
    }

    @Transactional
    public void seed() {        Map<String, Permission> permissions = ensurePermissions();
        ensureRoles(permissions);
        Map<String, User> users = ensureUsers();
        seedDirectory(users);
        seedFleetRoutingAndPeriod();
        ensureSettings();
        log.info("DEV SEED complete: {} permissions, {} roles, {} accounts ready.",
                permissions.size(), ROLE_PERMISSIONS.size(), USER_SEEDS.size());
    }

    private Map<String, Permission> ensurePermissions() {
        Map<String, Permission> byCode = new LinkedHashMap<>();
        for (String code : Permissions.ALL) {
            Permission permission = permissionRepository.findByCode(code).orElseGet(() -> {
                Permission p = new Permission();
                p.setCode(code);
                p.setDescription(PERMISSION_DESCRIPTIONS.getOrDefault(code, code));
                return permissionRepository.save(p);
            });
            byCode.put(code, permission);
        }
        return byCode;
    }

    private void ensureRoles(Map<String, Permission> permissions) {
        ROLE_PERMISSIONS.forEach((name, codes) -> {
            Role role = roleRepository.findByName(name).orElseGet(() -> {
                Role r = new Role();
                r.setName(name);
                r.setDescription(ROLE_DESCRIPTIONS.get(name));
                return roleRepository.save(r);
            });
            Set<String> wanted = new LinkedHashSet<>(Arrays.asList(codes));
            Set<String> current = new LinkedHashSet<>();
            role.getPermissions().forEach(p -> current.add(p.getCode()));
            if (!current.equals(wanted)) {
                Set<Permission> resolved = new LinkedHashSet<>();
                for (String code : wanted) {
                    Permission permission = permissions.get(code);
                    if (permission == null) {
                        throw new IllegalStateException(
                                "Role " + name + " references unknown permission " + code);
                    }
                    resolved.add(permission);
                }
                role.setPermissions(resolved);
                roleRepository.save(role);
            }
        });
    }

    private Map<String, User> ensureUsers() {
        Map<String, User> byEmail = new LinkedHashMap<>();
        for (UserSeed seed : USER_SEEDS) {
            Role role = roleRepository.findByName(seed.role()).orElseThrow(
                    () -> new IllegalStateException("Role missing: " + seed.role()));
            User user = userRepository.findByEmail(seed.email()).orElseGet(() -> {
                User u = new User();
                u.setEmail(seed.email());
                u.setDisplayName(seed.displayName());
                u.setPasswordHash(passwordEncoder.encode(DEV_PASSWORD));
                u.setEnabled(true);
                u.setActive(true);
                u.setEmailVerified(true);
                u.getRoles().add(role);
                return userRepository.save(u);
            });
            boolean hasRole = user.getRoles().stream()
                    .anyMatch(r -> r.getName().equals(seed.role()));
            if (!hasRole) {
                user.getRoles().add(role);
                user = userRepository.save(user);
            }
            byEmail.put(seed.email(), user);
        }
        return byEmail;
    }

    // -------------------------------------------------------------- directory
    private void seedDirectory(Map<String, User> users) {
        Faculty engineering = ensureFaculty("ENG", "Faculty of Engineering");
        ensureFaculty("SCI", "Faculty of Science");
        ensureFaculty("MED", "Faculty of Medicine");
        // University of East Capital — official faculties (uec.edu.eg)
        ensureFaculty("PHT", "Faculty of Physical Therapy");
        ensureFaculty("CSIT", "Faculty of Computer Science and Information Technology");
        ensureFaculty("ECON", "Faculty of Economics & Business Administration");
        ensureFaculty("DENT", "Faculty of Dentistry");
        ensureFaculty("PHARM", "Faculty of Pharmacy");
        ensureFaculty("ART", "Faculty of Arts and Design");
        ensureFaculty("MASS", "Faculty of Mass Communication");

        Department it = ensureDepartment("IT", "Information Technology");
        ensureDepartment("HR", "Human Resources");
        ensureDepartment("MNT", "Maintenance & Fleet");

        ensureStudent(users.get("student1@utms.local"),
                "20260001", "Ahmed El-Sayed", engineering, "+201001234567");
        ensureEmployee(users.get("employee1@utms.local"),
                "EMP-1001", "Mona Hassan", it, "+201102345678");

        ensureDriver(users.get("driver@utms.local"), "DRV-001", "Sami Kamal",
                "D-1234567", "+201009876543", "driver@utms.local");
        ensureDriver(null, "DRV-002", "Ahmed Fathy", "D-2345678", "+201011122334", null);
        ensureDriver(null, "DRV-003", "Mahmoud Nabil", "D-3456789", "+201022233445", null);
    }

    private Faculty ensureFaculty(String code, String name) {
        return facultyRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            Faculty f = new Faculty();
            f.setCode(code);
            f.setName(name);
            f.setActive(true);
            return facultyRepository.save(f);
        });
    }

    private Department ensureDepartment(String code, String name) {
        return departmentRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            Department d = new Department();
            d.setCode(code);
            d.setName(name);
            d.setActive(true);
            return departmentRepository.save(d);
        });
    }

    private void ensureStudent(User user, String number, String name,
                               Faculty faculty, String mobile) {
        studentRepository.findByUserId(user.getId()).orElseGet(() -> {
            Student s = new Student();
            s.setUserId(user.getId());
            s.setStudentNumber(number);
            s.setFullName(name);
            s.setFaculty(faculty);
            s.setMobile(mobile);
            s.setEmail(user.getEmail());
            s.setActive(true);
            return studentRepository.save(s);
        });
    }

    private void ensureEmployee(User user, String number, String name,
                                Department department, String mobile) {
        employeeRepository.findByUserId(user.getId()).orElseGet(() -> {
            Employee e = new Employee();
            e.setUserId(user.getId());
            e.setEmployeeNumber(number);
            e.setFullName(name);
            e.setDepartment(department);
            e.setMobile(mobile);
            e.setEmail(user.getEmail());
            e.setTransportEligible(true);
            e.setActive(true);
            return employeeRepository.save(e);
        });
    }

    private Driver ensureDriver(User user, String number, String name,
                                String license, String mobile, String email) {
        Driver driver = driverRepository.findByDriverNumberIgnoreCase(number).orElseGet(() -> {
            Driver d = new Driver();
            d.setDriverNumber(number);
            d.setFullName(name);
            d.setLicenseNumber(license);
            d.setMobile(mobile);
            d.setEmail(email);
            d.setActive(true);
            return driverRepository.save(d);
        });
        if (user != null && driver.getUserId() == null) {
            driver.setUserId(user.getId());
            if (driver.getEmail() == null) {
                driver.setEmail(user.getEmail());
            }
            driver = driverRepository.save(driver);
        }
        return driver;
    }

    // ---------------------------------------------------- fleet, routes, period
    private void seedFleetRoutingAndPeriod() {
        Driver d1 = driverRepository.findByDriverNumberIgnoreCase("DRV-001").orElseThrow();
        Driver d2 = driverRepository.findByDriverNumberIgnoreCase("DRV-002").orElseThrow();
        Driver d3 = driverRepository.findByDriverNumberIgnoreCase("DRV-003").orElseThrow();

        Bus bus1 = ensureBus("BUS-001", "EG-11223", 50, d1, "gps-bus-001");
        Bus bus2 = ensureBus("BUS-002", "EG-44556", 45, d2, "gps-bus-002");
        Bus bus3 = ensureBus("BUS-003", "EG-77889", 40, d3, "gps-bus-003");
        Bus bus4 = ensureBus("BUS-004", "EG-99001", 50, null, "gps-bus-004");

        Route nasr = ensureRoute("R1", "Nasr City → Campus",
                "Nasr City", "UEC Campus", LocalTime.of(8, 15), 45,
                RouteDirection.MORNING_TO_UNIVERSITY,
                "Morning service from Nasr City to the university.");
        Route heliopolis = ensureRoute("R2", "Heliopolis → Campus",
                "Heliopolis", "UEC Campus", LocalTime.of(8, 0), 50,
                RouteDirection.MORNING_TO_UNIVERSITY,
                "Morning service from Heliopolis to the university.");
        Route evening = ensureRoute("R3", "Campus → Nasr City",
                "UEC Campus", "Nasr City", LocalTime.of(17, 15), 45,
                RouteDirection.RETURN_FROM_UNIVERSITY,
                "Evening return service to Nasr City.");

        ensureStops(nasr, List.of(
                new StopSeed("Arab League St. & Makram", "Arab League St., Nasr City",
                        "30.059700", "31.331000", 1, LocalTime.of(7, 30)),
                new StopSeed("City Stars Mall", "Omar Ali St., Nasr City",
                        "30.055600", "31.345000", 2, LocalTime.of(7, 40)),
                new StopSeed("Roxy Square", "Roxy, Heliopolis",
                        "30.051100", "31.344100", 3, LocalTime.of(7, 48)),
                new StopSeed("UEC Campus Gate", "Main Gate, UEC Campus",
                        "30.062400", "31.326600", 4, LocalTime.of(8, 15))));
        ensureStops(heliopolis, List.of(
                new StopSeed("Heliopolis Square", "Abbassia, Heliopolis",
                        "30.086700", "31.324200", 1, LocalTime.of(7, 15)),
                new StopSeed("Merghany St.", "El Merghany St., Heliopolis",
                        "30.080300", "31.333300", 2, LocalTime.of(7, 25)),
                new StopSeed("Kobry Al-Kobba", "Kobry Al-Kobba Bridge",
                        "30.075700", "31.321800", 3, LocalTime.of(7, 40)),
                new StopSeed("UEC Campus Gate", "Main Gate, UEC Campus",
                        "30.062400", "31.326600", 4, LocalTime.of(8, 0))));
        ensureStops(evening, List.of(
                new StopSeed("UEC Campus Gate", "Main Gate, UEC Campus",
                        "30.062400", "31.326600", 1, LocalTime.of(17, 15)),
                new StopSeed("Roxy Square", "Roxy, Heliopolis",
                        "30.051100", "31.344100", 2, LocalTime.of(17, 40)),
                new StopSeed("City Stars Mall", "Omar Ali St., Nasr City",
                        "30.055600", "31.345000", 3, LocalTime.of(17, 50)),
                new StopSeed("Arab League St. & Makram", "Arab League St., Nasr City",
                        "30.059700", "31.331000", 4, LocalTime.of(18, 0))));

        SubscriptionPeriod period = ensureCurrentPeriod();
        ensureAssignment(nasr, bus1, d1, period);
        ensureAssignment(nasr, bus2, d2, period);
        ensureAssignment(heliopolis, bus3, d3, period);
        ensureAssignment(evening, bus4, d1, period);
    }

    private record StopSeed(String name, String address, String lat, String lon,
                            int sequence, LocalTime pickup) {}

    private Bus ensureBus(String number, String plate, int capacity, Driver driver, String gps) {
        return busRepository.findByBusNumberIgnoreCase(number).orElseGet(() -> {
            Bus b = new Bus();
            b.setBusNumber(number);
            b.setPlateNumber(plate);
            b.setCapacity(capacity);
            b.setStatus(BusStatus.AVAILABLE);
            b.setDriver(driver);
            b.setGpsDeviceId(gps);
            b.setActive(true);
            return busRepository.save(b);
        });
    }

    private Route ensureRoute(String code, String name, String origin, String destination,
                              LocalTime arrival, int duration, RouteDirection direction,
                              String description) {
        return routeRepository.findByRouteCodeIgnoreCase(code).orElseGet(() -> {
            Route r = new Route();
            r.setRouteCode(code);
            r.setRouteName(name);
            r.setOrigin(origin);
            r.setDestination(destination);
            r.setArrivalTime(arrival);
            r.setDurationMinutes(duration);
            r.setDirection(direction);
            r.setDescription(description);
            r.setActive(true);
            return routeRepository.save(r);
        });
    }

    private void ensureStops(Route route, List<StopSeed> seeds) {
        if (!routeStopRepository.findByRouteIdOrderBySequenceAsc(route.getId()).isEmpty()) {
            return;
        }
        for (StopSeed seed : seeds) {
            RouteStop stop = new RouteStop();
            stop.setRoute(route);
            stop.setStopName(seed.name());
            stop.setAddress(seed.address());
            stop.setLatitude(new BigDecimal(seed.lat()));
            stop.setLongitude(new BigDecimal(seed.lon()));
            stop.setSequence(seed.sequence());
            stop.setExpectedPickupTime(seed.pickup());
            stop.setActive(true);
            routeStopRepository.save(stop);
        }
    }

    private SubscriptionPeriod ensureCurrentPeriod() {
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end = start.plusMonths(4).minusDays(1);
        String name = termName(start);
        return periodRepository.findByNameIgnoreCase(name).orElseGet(() -> {
            SubscriptionPeriod p = new SubscriptionPeriod();
            p.setName(name);
            p.setStartDate(start);
            p.setEndDate(end);
            p.setActive(true);
            return periodRepository.save(p);
        });
    }

    private static String termName(LocalDate monthStart) {
        int month = monthStart.getMonthValue();
        String term = month >= 8 && month <= 12 ? "Fall"
                : month >= 1 && month <= 5 ? "Spring" : "Summer";
        return term + " " + monthStart.getYear();
    }

    private void ensureAssignment(Route route, Bus bus, Driver driver, SubscriptionPeriod period) {
        if (routeAssignmentRepository.existsByRouteIdAndBusIdAndSubscriptionPeriodId(
                route.getId(), bus.getId(), period.getId())) {
            return;
        }
        RouteAssignment assignment = new RouteAssignment();
        assignment.setRoute(route);
        assignment.setBus(bus);
        assignment.setDriver(driver);
        assignment.setSubscriptionPeriod(period);
        assignment.setActive(true);
        routeAssignmentRepository.save(assignment);
    }

    // ------------------------------------------------------------- settings
    /** The only key business code reads (ApplicationService.approve); keep it editable. */
    private void ensureSettings() {
        ensureSetting("subscription.default_fee", "500",
                "Default subscription fee (EGP) charged when an application is approved");
    }

    private void ensureSetting(String key, String value, String description) {
        if (settingRepository.findById(key).isPresent()) {
            return;
        }
        SystemSetting setting = new SystemSetting();
        setting.setSettingKey(key);
        setting.setValue(value);
        setting.setType("STRING");
        setting.setDescription(description);
        settingRepository.save(setting);
    }

    /** Exposed for tests: the account list the README documents. */
    static List<String> seededEmails() {
        List<String> emails = new ArrayList<>();
        USER_SEEDS.forEach(seed -> emails.add(seed.email()));
        return emails;
    }
}
