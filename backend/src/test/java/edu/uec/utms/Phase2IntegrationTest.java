package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import edu.uec.utms.boarding.BoardingRecordRepository;
import edu.uec.utms.boarding.DailyUsageRepository;
import edu.uec.utms.boarding.NoShowFlagRepository;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.EmployeeRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteAssignment;
import edu.uec.utms.routing.RouteAssignmentRepository;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.TripRepository;
import edu.uec.utms.subscription.QrCredentialRepository;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import edu.uec.utms.subscription.TripPassengerRepository;
import edu.uec.utms.subscription.WaitingListEntryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Shared fixtures for Phase 2 integration tests (trips, QR, boarding, allocation). */
abstract class Phase2IntegrationTest extends AbstractIntegrationTest {

    @Autowired protected TripRepository tripRepository;
    @Autowired protected RouteRepository routeRepository;
    @Autowired protected BusRepository busRepository;
    @Autowired protected DriverRepository driverRepository;
    @Autowired protected SubscriptionRepository subscriptionRepository;
    @Autowired protected SubscriptionPeriodRepository periodRepository;    @Autowired protected RouteAssignmentRepository assignmentRepository;
    @Autowired protected QrCredentialRepository qrCredentialRepository;
    @Autowired protected BoardingRecordRepository boardingRepository;
    @Autowired protected DailyUsageRepository dailyUsageRepository;
    @Autowired protected TripPassengerRepository passengerRepository;
    @Autowired protected NoShowFlagRepository noShowRepository;
    @Autowired protected EmployeeRepository employeeRepository;
    @Autowired protected WaitingListEntryRepository waitingListEntryRepository;

    protected SubscriptionPeriod livePeriod() {
        return periodRepository.findByActiveTrueOrderByStartDateDesc()
                .stream().findFirst().orElseThrow();
    }

    protected Route route(String code) {
        return routeRepository.findByRouteCodeIgnoreCase(code).orElseThrow();
    }

    protected Bus bus(String number) {
        return busRepository.findByBusNumberIgnoreCase(number).orElseThrow();
    }

    protected Driver driver(String number) {
        return driverRepository.findByDriverNumberIgnoreCase(number).orElseThrow();
    }

    protected Driver newDriver(String prefix) {
        Driver d = new Driver();
        d.setDriverNumber(prefix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        d.setFullName("Test Driver " + prefix);
        d.setLicenseNumber("L-" + UUID.randomUUID().toString().substring(0, 8));
        d.setMobile("+201000000000");
        d.setActive(true);
        return driverRepository.save(d);
    }

    protected Student studentOf(User user) {
        return studentRepository.findByUserId(user.getId()).orElseThrow();
    }

    protected Subscription newSubscription(User user, Route route, SubscriptionStatus status) {
        Subscription s = new Subscription();
        s.setStudent(studentOf(user));
        s.setSubscriptionPeriod(livePeriod());
        s.setRoute(route);
        s.setStatus(status);
        s.setAppliedAt(Instant.now());
        s.setStartDate(LocalDate.now().minusDays(30));
        s.setEndDate(LocalDate.now().plusDays(60));
        return subscriptionRepository.save(s);
    }

    protected Route newRoute(String code) {
        Route r = new Route();
        r.setRouteCode(code);
        r.setRouteName("Test route " + code);
        r.setOrigin("Origin " + code);
        r.setDestination("Campus");
        r.setArrivalTime(LocalTime.of(7, 30));
        r.setDurationMinutes(45);
        r.setDirection(RouteDirection.BIDIRECTIONAL);
        r.setActive(true);
        return routeRepository.save(r);
    }

    protected Bus newBus(String number, int capacity) {
        Bus b = new Bus();
        b.setBusNumber(number);
        b.setPlateNumber("EG-" + number);
        b.setCapacity(capacity);
        b.setActive(true);
        return busRepository.save(b);
    }

    protected RouteAssignment newAssignment(Route route, Bus bus, Driver driver) {
        RouteAssignment a = new RouteAssignment();
        a.setRoute(route);
        a.setBus(bus);
        a.setDriver(driver);
        a.setSubscriptionPeriod(livePeriod());
        a.setActive(true);
        return assignmentRepository.save(a);
    }

    protected UUID scheduleTrip(String token, UUID routeId, UUID busId, UUID driverId,
                                LocalDate date, String direction, Instant start) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("routeId", routeId.toString());
        body.put("busId", busId.toString());
        if (driverId != null) {
            body.put("driverId", driverId.toString());
        }
        body.put("tripDate", date.toString());
        body.put("direction", direction);
        body.put("scheduledStart", start.toString());
        MvcResult result = mockMvc.perform(post("/api/trips")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(jsonNode(result).path("data").path("id").asText());
    }

    protected void tripAction(String token, UUID tripId, String action) throws Exception {
        mockMvc.perform(post("/api/trips/" + tripId + "/" + action)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    protected String issueQr(String adminToken, UUID subscriptionId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/qr/issue")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subscriptionId", subscriptionId.toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonNode(result).path("data").path("rawToken").asText();
    }

    protected JsonNode scan(String scannerToken, UUID tripId, String rawToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/boarding/scan")
                        .header("Authorization", bearer(scannerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tripId", tripId.toString(), "token", rawToken))))
                .andExpect(status().isOk())
                .andReturn();
        return jsonNode(result).path("data");
    }
}
