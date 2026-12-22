package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.identity.User;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionStatus;
import edu.uec.utms.subscription.TripPassenger;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * QR credentials + boarding scans (ROADMAP Phase 2): issue/revoke/rotate,
 * APPROVED/DENIED codes without PII leakage, duplicate + concurrent scans,
 * morning/evening independence, capacity races, employee boarding, no-shows.
 */
class BoardingIntegrationTest extends Phase2IntegrationTest {

    @Test
    void scanApproveHappyPath() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-happy");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate day = LocalDate.now().plusDays(11);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BH").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        JsonNode data = scan(admin, tripId, raw);
        assertEquals("APPROVED", data.path("result").asText());
        assertEquals("Test board-happy", data.path("passengerName").asText());
        assertTrue(data.path("boardingId").asText().length() > 10);

        // monitor log shows the approval and the seat count moved
        mockMvc.perform(get("/api/boarding/trips/" + tripId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].result").value("APPROVED"))
                .andExpect(jsonPath("$.data[0].passengerName").value("Test board-happy"));
        mockMvc.perform(get("/api/trips/" + tripId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passengerCount").value(1));
    }

    @Test
    void duplicateScanIsDenied() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-dup");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate day = LocalDate.now().plusDays(12);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BD").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        assertEquals("APPROVED", scan(admin, tripId, raw).path("result").asText());
        JsonNode second = scan(admin, tripId, raw);
        assertEquals("DENIED", second.path("result").asText());
        assertEquals("QR_ALREADY_USED", second.path("denialCode").asText());
        // no PII on denials
        assertTrue(second.path("passengerName").isMissingNode());
    }

    @Test
    void concurrentScansApproveExactlyOnce() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-race");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate day = LocalDate.now().plusDays(13);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                newDriver("BR").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                gate.await();
                MvcResult result = mockMvc.perform(post("/api/boarding/scan")
                                .header("Authorization", bearer(admin))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("tripId", tripId.toString(), "token", raw))))
                        .andReturn();
                int http = result.getResponse().getStatus();
                if (http != 200) {
                    return "HTTP-" + http;
                }
                return jsonNode(result).path("data").path("result").asText()
                        + ":" + jsonNode(result).path("data").path("denialCode").asText();
            }));
        }
        gate.countDown();
        int approved = 0;
        for (Future<String> f : futures) {
            String outcome = f.get();
            if ("APPROVED:".equals(outcome)) {
                approved++;
            }
        }
        pool.shutdown();
        assertEquals(1, approved, "exactly one concurrent scan must win");
        assertEquals(1, tripRepository.findById(tripId).orElseThrow().getPassengerCount());
    }

    @Test
    void morningAndEveningAreIndependent() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-mix");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());
        UUID driverId = newDriver("BM").getId();

        LocalDate day = LocalDate.now().plusDays(14);
        UUID morning = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                driverId, day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        UUID evening = scheduleTrip(admin, route("R1").getId(), bus("BUS-004").getId(),
                driverId, day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));
        tripAction(admin, morning, "start");

        assertEquals("APPROVED", scan(admin, morning, raw).path("result").asText());
        // the morning shift ends before the evening one starts (one active trip per driver)
        tripAction(admin, morning, "depart");
        tripAction(admin, morning, "arrive");
        tripAction(admin, morning, "complete");
        tripAction(admin, evening, "start");
        // evening leg is independent of the morning leg
        assertEquals("APPROVED", scan(admin, evening, raw).path("result").asText());
        tripAction(admin, evening, "depart");
        tripAction(admin, evening, "arrive");
        tripAction(admin, evening, "complete");
        // second morning service, different bus/time
        UUID morning2 = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                driverId, day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(9000));
        tripAction(admin, morning2, "start");
        // ...but the morning slot is already consumed
        JsonNode reuse = scan(admin, morning2, raw);
        assertEquals("DENIED", reuse.path("result").asText());
        assertEquals("QR_ALREADY_USED", reuse.path("denialCode").asText());
    }

    @Test
    void revokedAndUnknownTokensAreDeniedWithoutPii() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-revoke");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate day = LocalDate.now().plusDays(15);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BR").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        JsonNode unknown = scan(admin, tripId, "not-a-real-token");
        assertEquals("DENIED", unknown.path("result").asText());
        assertEquals("QR_INVALID", unknown.path("denialCode").asText());
        assertTrue(unknown.path("passengerName").isMissingNode());

        // revoke via API, then the same token is dead
        UUID credId = qrCredentialRepository
                .findActiveByStudentId(studentOf(user).getId(),
                        edu.uec.utms.subscription.QrCredential.QrStatus.ACTIVE)
                .get(0).getId();
        mockMvc.perform(post("/api/qr/" + credId + "/revoke")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "LOST_PHONE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVOKED"));
        JsonNode dead = scan(admin, tripId, raw);
        assertEquals("DENIED", dead.path("result").asText());
        assertEquals("QR_REVOKED", dead.path("denialCode").asText());
        assertTrue(dead.path("passengerName").isMissingNode());
    }

    @Test
    void wrongRouteAndBadStatesAreDenied() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-route");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());
        UUID driverId = newDriver("BW").getId();

        LocalDate day = LocalDate.now().plusDays(16);
        UUID r2trip = scheduleTrip(admin, route("R2").getId(), bus("BUS-003").getId(),
                driverId, day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, r2trip, "start");
        JsonNode wrong = scan(admin, r2trip, raw);
        assertEquals("DENIED", wrong.path("result").asText());
        assertEquals("QR_WRONG_ROUTE", wrong.path("denialCode").asText());

        // scheduled (not boarding) trip refuses scans
        UUID idle = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                driverId, day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));
        JsonNode early = scan(admin, idle, raw);
        assertEquals("DENIED", early.path("result").asText());
        assertEquals("TRIP_NOT_ACTIVE", early.path("denialCode").asText());

        // suspended subscription cannot board
        sub.setStatus(SubscriptionStatus.SUSPENDED);
        subscriptionRepository.save(sub);
        UUID trip = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                newDriver("BW2").getId(), day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(25000));
        tripAction(admin, trip, "start");
        JsonNode frozen = scan(admin, trip, raw);
        assertEquals("DENIED", frozen.path("result").asText());
        assertEquals("SUBSCRIPTION_NOT_ACTIVE", frozen.path("denialCode").asText());
    }

    @Test
    void capacityRaceApprovesExactlyOneSeat() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        Bus tiny = newBus("BUS-CAP" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(), 1);

        List<String> tokens = new ArrayList<>();
        for (String name : List.of("cap-a", "cap-b", "cap-c")) {
            User u = newStudent(name);
            tokens.add(issueQr(admin, newSubscription(u, route("R1"), SubscriptionStatus.ACTIVE).getId()));
        }
        LocalDate day = LocalDate.now().plusDays(17);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), tiny.getId(),
                newDriver("BC").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (String token : tokens) {
            futures.add(pool.submit(() -> {
                gate.await();
                MvcResult result = mockMvc.perform(post("/api/boarding/scan")
                                .header("Authorization", bearer(admin))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("tripId", tripId.toString(), "token", token))))
                        .andReturn();
                if (result.getResponse().getStatus() != 200) {
                    return "HTTP-" + result.getResponse().getStatus();
                }
                return jsonNode(result).path("data").path("result").asText()
                        + ":" + jsonNode(result).path("data").path("denialCode").asText();
            }));
        }
        gate.countDown();
        int approved = 0, full = 0;
        for (Future<String> f : futures) {
            String outcome = f.get();
            if (outcome.startsWith("APPROVED")) {
                approved++;
            } else if (outcome.contains("CAPACITY_FULL")) {
                full++;
            }
        }
        pool.shutdown();
        assertEquals(1, approved);
        assertEquals(2, full);
        assertEquals(1, tripRepository.findById(tripId).orElseThrow().getPassengerCount());
    }

    @Test
    void employeeBoardingRules() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        var employee = employeeRepository.findByUserId(
                userRepository.findByEmail("employee1@utms.local").orElseThrow().getId()).orElseThrow();
        employee.setTransportEligible(true);
        employee.setActive(true);
        employeeRepository.save(employee);

        LocalDate day = LocalDate.now().plusDays(18);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BE").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        MvcResult first = mockMvc.perform(post("/api/boarding/employee")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(),
                                "employeeId", employee.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("APPROVED"))
                .andExpect(jsonPath("$.data.passengerType").value("EMPLOYEE"))
                .andReturn();
        assertFalse(jsonNode(first).path("data").path("passengerName").asText().isBlank());

        // duplicate employee boarding is denied
        mockMvc.perform(post("/api/boarding/employee")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(),
                                "employeeId", employee.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("DENIED"))
                .andExpect(jsonPath("$.data.denialCode").value("QR_ALREADY_USED"));

        // ineligible employees cannot board
        employee.setTransportEligible(false);
        employeeRepository.save(employee);
        UUID trip2 = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BE2").getId(), day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));
        tripAction(admin, trip2, "start");
        mockMvc.perform(post("/api/boarding/employee")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", trip2.toString(),
                                "employeeId", employee.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("DENIED"))
                .andExpect(jsonPath("$.data.denialCode").value("EMPLOYEE_NOT_ELIGIBLE"));
    }

    @Test
    void noShowsAreFlaggedOnCompletion() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("board-noshow");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);

        LocalDate day = LocalDate.now().plusDays(19);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BN").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        // allocated (manifest row) but never boarded
        TripPassenger manifest = new TripPassenger();
        manifest.setTrip(tripRepository.findById(tripId).orElseThrow());
        manifest.setPassengerType(TripPassenger.PassengerType.STUDENT);
        manifest.setStudent(studentOf(user));
        manifest.setBoarded(false);
        passengerRepository.save(manifest);

        tripAction(admin, tripId, "start");
        tripAction(admin, tripId, "depart");
        tripAction(admin, tripId, "arrive");
        tripAction(admin, tripId, "complete");

        assertTrue(noShowRepository.existsByStudentIdAndTripId(studentOf(user).getId(), tripId));
        assertEquals(1, studentRepository.findById(studentOf(user).getId()).orElseThrow()
                .getConsecutiveNoShows());
        // completed trips are closed for boarding
        JsonNode closed = scan(admin, tripId, issueQr(admin, sub.getId()));
        assertEquals("DENIED", closed.path("result").asText());
        assertEquals("TRIP_CLOSED", closed.path("denialCode").asText());
    }

    @Test
    void scannerAuthorizationRules() throws Exception {        String admin = loginAsDev("admin@utms.local");
        String supervisorToken = loginAsDev("supervisor@utms.local");
        String driverToken = loginAsDev("driver@utms.local");
        User outsider = newStudent("board-outsider");
        String outsiderToken = login(outsider.getEmail(), DEV_PASSWORD);
        User user = newStudent("board-authz");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate day = LocalDate.now().plusDays(20);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BA").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        // supervisors and other drivers can scan (BOARDING_SCAN) but not someone else's trip
        JsonNode denied = scan(supervisorToken, tripId, raw);
        assertEquals("DENIED", denied.path("result").asText());
        assertEquals("UNAUTHORIZED_SCANNER", denied.path("denialCode").asText());
        JsonNode deniedDriver = scan(driverToken, tripId, raw);
        assertEquals("DENIED", deniedDriver.path("result").asText());
        assertEquals("UNAUTHORIZED_SCANNER", deniedDriver.path("denialCode").asText());

        // students have no scan permission at all -> 403, and the monitor is forbidden too
        mockMvc.perform(post("/api/boarding/scan")
                        .header("Authorization", bearer(outsiderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(), "token", raw))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/boarding/trips/" + tripId)
                        .header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeeMeEndpoint() throws Exception {
        String employeeToken = loginAsDev("employee1@utms.local");
        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("employee1@utms.local"));

        User student = newStudent("emp-me-neg");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/employees/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void employeeLookupBoardAndMyRides() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String driverToken = loginAsDev("driver@utms.local");
        var employee = employeeRepository.findByUserId(
                userRepository.findByEmail("employee1@utms.local").orElseThrow().getId())
                .orElseThrow();
        employee.setTransportEligible(true);
        employee.setActive(true);
        employeeRepository.save(employee);

        // driver finds the employee by name fragment
        MvcResult lookup = mockMvc.perform(get("/api/employees/search-eligible")
                        .param("q", "Mona")
                        .header("Authorization", bearer(driverToken)))
                .andExpect(status().isOk())
                .andReturn();
        boolean listed = false;
        for (var row : jsonNode(lookup).path("data")) {
            if (employee.getId().toString().equals(row.path("id").asText())) {
                listed = true;
            }
        }
        assertTrue(listed, "eligible employee missing from lookup");

        // board, then the ride appears in the employee's own history
        LocalDate day = LocalDate.now().plusDays(21);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("BE3").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");
        mockMvc.perform(post("/api/boarding/employee")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(),
                                "employeeId", employee.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result").value("APPROVED"));

        String employeeToken = loginAsDev("employee1@utms.local");
        MvcResult rides = mockMvc.perform(get("/api/boarding/my-rides")
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(jsonNode(rides).path("data").size() >= 1);
        assertEquals("R1", jsonNode(rides).path("data").path(0).path("routeCode").asText());
        assertEquals("BUS-001", jsonNode(rides).path("data").path(0).path("busNumber").asText());

        // students have no employee profile -> 404
        User student = newStudent("emp-rides-neg");
        mockMvc.perform(get("/api/boarding/my-rides")
                        .header("Authorization", bearer(login(student.getEmail(), DEV_PASSWORD))))
                .andExpect(status().isNotFound());
    }
}
