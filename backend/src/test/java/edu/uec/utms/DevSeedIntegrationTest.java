package edu.uec.utms;

import edu.uec.utms.common.seed.DevSeedService;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.EmployeeRepository;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.identity.PermissionRepository;
import edu.uec.utms.identity.Role;
import edu.uec.utms.identity.RoleRepository;
import edu.uec.utms.routing.RouteAssignmentRepository;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.security.Permissions;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the dev seed promised by README.md: permissions, the 9-role matrix
 * from ARCHITECTURE §5, the 8 documented accounts, and the operational baseline
 * (directory, fleet, routes, period, assignments) — plus restart idempotency.
 */
class DevSeedIntegrationTest extends AbstractIntegrationTest {

    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DevSeedService devSeedService;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private DriverRepository driverRepository;
    @Autowired private BusRepository busRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private RouteAssignmentRepository routeAssignmentRepository;
    @Autowired private SubscriptionPeriodRepository periodRepository;

    @Test
    void seedsEveryPermissionConstant() {
        assertEquals(Permissions.ALL.length, permissionRepository.count());
        for (String code : Permissions.ALL) {
            assertTrue(permissionRepository.findByCode(code).isPresent(),
                    "Missing permission row: " + code);
        }
    }

    @Test
    void seedsNineRolesWithTheArchitectureMatrix() {
        assertEquals(9, roleRepository.count());

        assertEquals(Permissions.ALL.length, permissionsOf(SUPER_ADMIN).size(),
                "SUPER_ADMIN must hold every permission");
        assertTrue(permissionsOf("TRANSPORT_MANAGER").containsAll(Set.of(
                Permissions.ROUTE_MANAGE, Permissions.BUS_MANAGE, Permissions.DRIVER_MANAGE,
                Permissions.APPLICATION_REVIEW, Permissions.SUBSCRIPTION_MANAGE,
                Permissions.PAYMENT_VIEW, Permissions.PAYMENT_CONFIRM)));
        assertTrue(permissionsOf("TRANSPORT_SUPERVISOR").containsAll(Set.of(
                Permissions.APPLICATION_REVIEW, Permissions.SUBSCRIPTION_MANAGE,
                Permissions.TRIP_MONITOR)));
        assertTrue(permissionsOf("ACCOUNTING").containsAll(Set.of(
                Permissions.PAYMENT_VIEW, Permissions.PAYMENT_CONFIRM)));
        assertFalse(permissionsOf("ACCOUNTING").contains(Permissions.SETTINGS_MANAGE),
                "Accounting must not manage system settings");
        assertEquals(Set.of(Permissions.TRIP_OPERATE, Permissions.BOARDING_SCAN),
                permissionsOf("DRIVER"),
                "Drivers only operate trips");
        assertTrue(permissionsOf("ICT_ADMIN").containsAll(Set.of(
                Permissions.USER_MANAGE, Permissions.AUDIT_VIEW, Permissions.SETTINGS_MANAGE)));
        assertTrue(permissionsOf("STUDENT").isEmpty());
        assertTrue(permissionsOf("EMPLOYEE").isEmpty());
    }

    @Test
    void seedsTheEightDocumentedAccounts() {
        // Other suites create throwaway accounts, so only the floor is stable.
        assertTrue(userRepository.count() >= 8,
                "the 8 documented accounts must exist (plus any test fixtures)");
        for (String email : List.of("admin@utms.local", "transport@utms.local",
                "accounting@utms.local", "driver@utms.local", "supervisor@utms.local",
                "student1@utms.local", "employee1@utms.local", "ict@utms.local")) {
            var user = userRepository.findByEmail(email).orElseThrow(
                    () -> new AssertionError("Seeded account missing: " + email));
            assertTrue(user.isUsable(), email + " must be enabled and active");
            assertNotNull(user.getPasswordHash(), email + " must have a password");
            assertEquals(1, user.getRoles().size(), email + " must hold exactly one role");
        }
    }

    @Test
    void seededAdminCanLogInAndSeesItsPermissions() throws Exception {
        String token = loginAsDev("admin@utms.local");
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("admin@utms.local"))
                .andExpect(jsonPath("$.data.roles", hasItem("SUPER_ADMIN")))
                .andExpect(jsonPath("$.data.permissions", hasItem(Permissions.USER_MANAGE)));
    }

    @Test
    void seedsDirectoryFleetRoutesAndLivePeriod() {
        assertTrue(facultyRepository.count() >= 3);
        assertTrue(employeeRepository.count() >= 1);
        assertTrue(driverRepository.count() >= 3);
        assertTrue(busRepository.count() >= 4);
        assertTrue(routeRepository.count() >= 3);
        assertTrue(routeStopRepository.count() >= 12, "Every seeded route needs stops");
        assertTrue(routeAssignmentRepository.count() >= 4,
                "Each seeded route is assigned a bus for the live period");
        assertTrue(studentRepository.findByUserId(
                        userRepository.findByEmail("student1@utms.local").orElseThrow().getId())
                .isPresent(), "student1 needs a Student profile to apply");

        SubscriptionPeriod period = periodRepository.findAll().stream()
                .filter(SubscriptionPeriod::isActive)
                .findFirst().orElseThrow();
        assertFalse(period.getStartDate().isAfter(LocalDate.now()), "period already started");
        assertFalse(period.getEndDate().isBefore(LocalDate.now()), "period still running");
    }

    @Test
    void seedingIsIdempotentAcrossRestarts() {
        long users = userRepository.count();
        long roles = roleRepository.count();
        long permissions = permissionRepository.count();
        long students = studentRepository.count();
        long buses = busRepository.count();
        long routes = routeRepository.count();
        long stops = routeStopRepository.count();
        long assignments = routeAssignmentRepository.count();
        long periods = periodRepository.count();

        devSeedService.seed(); // simulated second boot

        assertEquals(users, userRepository.count());
        assertEquals(roles, roleRepository.count());
        assertEquals(permissions, permissionRepository.count());
        assertEquals(students, studentRepository.count());
        assertEquals(buses, busRepository.count());
        assertEquals(routes, routeRepository.count());
        assertEquals(stops, routeStopRepository.count());
        assertEquals(assignments, routeAssignmentRepository.count());
        assertEquals(periods, periodRepository.count());
    }

    private static final String SUPER_ADMIN = "SUPER_ADMIN";

    private Set<String> permissionsOf(String roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow(
                () -> new AssertionError("Role missing: " + roleName));
        return role.getPermissions().stream().map(p -> p.getCode()).collect(Collectors.toSet());
    }
}
