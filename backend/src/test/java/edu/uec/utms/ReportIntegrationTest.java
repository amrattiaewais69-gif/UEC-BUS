package edu.uec.utms;

import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionStatus;
import edu.uec.utms.subscription.TripPassenger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Operational reports (ROADMAP Phase 4): every report in JSON + CSV, manager
 * only, computed over real flows (never fixtures that bypass the domain).
 */
class ReportIntegrationTest extends Phase2IntegrationTest {

    @Test
    void dailyBoardingTripsAndSubscriptionsReports() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String manager = loginAsDev("transport@utms.local");
        Fixture fx = fixture();
        User user = newStudent("rpt-board");
        Subscription sub = newSubscription(user, fx.route(), SubscriptionStatus.ACTIVE);
        String raw = issueQr(admin, sub.getId());

        LocalDate today = LocalDate.now();
        UUID morning = scheduleTrip(admin, fx.route().getId(), bus("BUS-001").getId(),
                newDriver("RP").getId(), today, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, morning, "start");
        assertEquals("APPROVED", scan(admin, morning, raw).path("result").asText());
        assertEquals("DENIED", scan(admin, morning, "garbage-token").path("result").asText());

        String day = today.toString();
        MvcResult report = mockMvc.perform(get("/api/reports/daily-boarding")
                        .param("date", day)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        var rows = jsonNode(report).path("data").path("rows");
        boolean found = false;
        for (var row : rows) {
            if (fx.routeCode().equals(row.path("route_code").asText())
                    && morning.toString().equals(row.path("trip_id").asText())) {
                found = true;
                assertEquals(1, row.path("approved").asInt());
                assertEquals(1, row.path("denied").asInt());
                assertEquals(1, row.path("students").asInt());
            }
        }
        assertTrue(found, "morning trip row missing");
        assertTrue(jsonNode(report).path("data").path("totals").path("approved").asLong() >= 1);

        // CSV twin returns the same rows as text
        MvcResult csv = mockMvc.perform(get("/api/reports/daily-boarding")
                        .param("date", day)
                        .param("format", "csv")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.parseMediaType("text/csv")))
                .andReturn();
        assertTrue(csv.getResponse().getContentAsString().contains(fx.routeCode()));

        // subscriptions breakdown contains the route
        MvcResult subs = mockMvc.perform(get("/api/reports/subscriptions")
                        .param("status", "ACTIVE")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        boolean subFound = false;
        for (var row : jsonNode(subs).path("data").path("rows")) {
            if (fx.routeCode().equals(row.path("route_code").asText())
                    && "ACTIVE".equals(row.path("status").asText())) {
                subFound = true;
            }
        }
        assertTrue(subFound, "subscription row missing");
    }

    @Test
    void tripsUtilizationNoShowsAndEmployeeReports() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String manager = loginAsDev("transport@utms.local");
        Fixture fx = fixture();
        LocalDate today = LocalDate.now();
        String day = today.toString();

        UUID tripId = scheduleTrip(admin, fx.route().getId(), bus("BUS-001").getId(),
                newDriver("RU").getId(), today, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        // one boarded student + one manifest-only no-show
        User rider = newStudent("rpt-rider");
        Subscription sub = newSubscription(rider, fx.route(), SubscriptionStatus.ACTIVE);
        scan(admin, tripId, issueQr(admin, sub.getId()));
        User ghost = newStudent("rpt-ghost");
        newSubscription(ghost, fx.route(), SubscriptionStatus.ACTIVE);
        TripPassenger manifest = new TripPassenger();
        manifest.setTrip(tripRepository.findById(tripId).orElseThrow());
        manifest.setPassengerType(TripPassenger.PassengerType.STUDENT);
        manifest.setStudent(studentOf(ghost));
        manifest.setBoarded(false);
        passengerRepository.save(manifest);

        // one employee boarding
        var employee = employeeRepository.findByUserId(
                userRepository.findByEmail("employee1@utms.local").orElseThrow().getId())
                .orElseThrow();
        employee.setTransportEligible(true);
        employee.setActive(true);
        employeeRepository.save(employee);
        mockMvc.perform(post("/api/boarding/employee")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(),
                                "employeeId", employee.getId().toString()))))
                .andExpect(status().isOk());

        tripAction(admin, tripId, "depart");
        tripAction(admin, tripId, "arrive");
        tripAction(admin, tripId, "complete");

        // trips report sees the completed trip
        MvcResult trips = mockMvc.perform(get("/api/reports/trips")
                        .param("from", day).param("to", day)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(jsonNode(trips).path("data").path("totals").path("total").asLong() >= 1);

        // utilization: 2 boarded on BUS-001 (capacity 50) -> positive load factor
        MvcResult util = mockMvc.perform(get("/api/reports/utilization")
                        .param("from", day).param("to", day)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        boolean utilFound = false;
        for (var row : jsonNode(util).path("data").path("rows")) {
            if (fx.routeCode().equals(row.path("route_code").asText())) {
                utilFound = true;
                assertTrue(row.path("boarded").asLong() >= 2);
                assertTrue(row.path("load_factor").asDouble() > 0);
            }
        }
        assertTrue(utilFound, "utilization row missing");

        // no-show flags the ghost
        MvcResult noShows = mockMvc.perform(get("/api/reports/no-shows")
                        .param("from", day).param("to", day)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        boolean ghostFound = false;
        for (var row : jsonNode(noShows).path("data").path("rows")) {
            if (studentOf(ghost).getStudentNumber().equals(
                    row.path("student_number").asText())) {
                ghostFound = true;
            }
        }
        assertTrue(ghostFound, "no-show row missing");

        // employee usage records the ride
        MvcResult usage = mockMvc.perform(get("/api/reports/employee-usage")
                        .param("from", day).param("to", day)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        boolean empFound = false;
        for (var row : jsonNode(usage).path("data").path("rows")) {
            if (employee.getEmployeeNumber().equals(row.path("employee_number").asText())) {
                empFound = true;
                assertTrue(row.path("trips_taken").asLong() >= 1);
            }
        }
        assertTrue(empFound, "employee usage row missing");
    }

    @Test
    void paymentsReportCollectsConfirmed() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        String accounting = loginAsDev("accounting@utms.local");
        Fixture fx = fixture();
        LocalDate today = LocalDate.now();

        User user = newStudent("rpt-pay");
        String studentToken = login(user.getEmail(), DEV_PASSWORD);
        MvcResult app = mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "periodId", livePeriod().getId().toString(),
                                "routeId", fx.route().getId().toString(),
                                "pickupPointId", fx.stopId().toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID applicationId = UUID.fromString(jsonNode(app).path("data").path("id").asText());
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pickupPointId", fx.stopId().toString()))))
                .andExpect(status().isOk());
        Subscription sub = subscriptionRepository.findByUserId(user.getId())
                .stream().findFirst().orElseThrow();
        UUID paymentId = paymentRepo().findBySubscriptionId(sub.getId()).orElseThrow().getId();
        mockMvc.perform(post("/api/payments/" + paymentId + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new BigDecimal("1200.00"),
                                "reference", "REC-RPT-1"))))
                .andExpect(status().isOk());

        MvcResult report = mockMvc.perform(get("/api/reports/payments")
                        .param("from", today.toString()).param("to", today.toString())
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andReturn();
        boolean paidFound = false;
        for (var row : jsonNode(report).path("data").path("rows")) {
            if ("PAID".equals(row.path("status").asText())) {
                paidFound = true;
                assertTrue(row.path("total_amount").asDouble() >= 1200.00);
            }
        }
        assertTrue(paidFound, "paid payments row missing");
        assertTrue(jsonNode(report).path("data").path("totals")
                .path("collected").asDouble() >= 1200.00);
    }

    @Test
    void reportsAreManagerOnly() throws Exception {
        User student = newStudent("rpt-denied");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        mockMvc.perform(get("/api/reports/trips")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/trips"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private record Fixture(Route route, String routeCode, UUID stopId) {
        UUID routeId() { return route.getId(); }
    }

    private Fixture fixture() {
        String code = "RR" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Route route = newRoute(code);
        RouteStop stop = new RouteStop();
        stop.setRoute(route);
        stop.setStopName("Report stop");
        stop.setSequence(1);
        stop.setActive(true);
        stop = routeStopRepository.save(stop);
        return new Fixture(route, code, stop.getId());
    }

    @Autowired
    private edu.uec.utms.routing.RouteStopRepository routeStopRepository;

    @Autowired
    private edu.uec.utms.subscription.PaymentRepository paymentRepository;

    private edu.uec.utms.subscription.PaymentRepository paymentRepo() {
        return paymentRepository;
    }
}
