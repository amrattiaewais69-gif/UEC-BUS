package edu.uec.utms;

import edu.uec.utms.directory.Driver;
import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionStatus;
import edu.uec.utms.tracking.BusLocationRepository;
import edu.uec.utms.tracking.GpsRetentionJob;
import edu.uec.utms.tracking.TripGpsPoint;
import edu.uec.utms.tracking.TripGpsPointRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GPS ingestion + live readings + ETA (ROADMAP Phase 3): driver-only posting,
 * open-trip guard, upsert/trail behavior, student scoping, ETA math, retention.
 */
class GpsTrackingIntegrationTest extends Phase2IntegrationTest {

    @Autowired private BusLocationRepository locationRepository;
    @Autowired private TripGpsPointRepository pointRepository;
    @Autowired private GpsRetentionJob retentionJob;

    @Test
    void driverPostsOwnTripLocation() throws Exception {
        var pair = newDriverUser("gps-drv");
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(31);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                pair.driver().getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        String driverToken = login(pair.user().getEmail(), DEV_PASSWORD);
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(driverToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "tripId", tripId.toString(),
                                "latitude", new BigDecimal("30.044400"),
                                "longitude", new BigDecimal("31.235700"),
                                "speedKph", new BigDecimal("32.5"),
                                "heading", 90))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.busId").value(bus("BUS-001").getId().toString()));

        assertTrue(locationRepository.findById(bus("BUS-001").getId()).isPresent());
        assertEquals(1, pointRepository.countByTripId(tripId));
    }

    @Test
    void ingestAuthorizationAndValidation() throws Exception {
        var pair = newDriverUser("gps-auth");
        var other = newDriverUser("gps-other");
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(32);

        UUID idle = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                pair.driver().getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        UUID open = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                other.driver().getId(), day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));
        tripAction(admin, open, "start");
        String token = login(pair.user().getEmail(), DEV_PASSWORD);

        // scheduled (not open) trip -> 409
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(fix(idle, "30.0", "31.0"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRIP_NOT_ACTIVE"));

        // someone else's open trip -> 403
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(fix(open, "30.0", "31.0"))))
                .andExpect(status().isForbidden());

        // out-of-range latitude -> 422
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(fix(open, "91.0", "31.0"))))
                .andExpect(status().isUnprocessableEntity());

        // bad heading -> 422
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "tripId", open.toString(),
                                "latitude", new BigDecimal("30.0"),
                                "longitude", new BigDecimal("31.0"),
                                "heading", 400))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void upsertLatestAndTrailHistory() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(33);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                newDriver("GT").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        postFix(admin, tripId, "30.000000", "31.000000");
        postFix(admin, tripId, "30.001000", "31.000000");

        // one latest row per bus, full history kept
        assertEquals(1, locationRepository.findAll().stream()
                .filter(l -> l.getBusId().equals(bus("BUS-002").getId())).count());
        assertEquals(2, pointRepository.countByTripId(tripId));

        String supervisor = loginAsDev("supervisor@utms.local");
        MvcResult trail = mockMvc.perform(get("/api/trips/" + tripId + "/track")
                        .header("Authorization", bearer(supervisor)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, jsonNode(trail).path("data").size());
        // chronological: first point first
        assertEquals(30.0, jsonNode(trail).path("data").path(0).path("latitude").asDouble());
    }

    @Test
    void studentSeesOwnBusOnly() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("gps-student");
        newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);
        String studentToken = login(user.getEmail(), DEV_PASSWORD);

        LocalDate day = LocalDate.now().plusDays(34);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("GS").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");
        postFix(admin, tripId, "30.044400", "31.235700");

        // own route's bus -> 200
        mockMvc.perform(get("/api/buses/" + bus("BUS-001").getId() + "/location")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.busNumber").value("BUS-001"));

        // another route's bus -> 403 (post a fix so the row exists first)
        UUID r2trip = scheduleTrip(admin, route("R2").getId(), bus("BUS-003").getId(),
                newDriver("GS2").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(9000));
        tripAction(admin, r2trip, "start");
        postFix(admin, r2trip, "30.100000", "31.300000");
        mockMvc.perform(get("/api/buses/" + bus("BUS-003").getId() + "/location")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());

        // operations feed is monitor-only
        mockMvc.perform(get("/api/buses/live")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/buses/live")
                        .header("Authorization", bearer(loginAsDev("supervisor@utms.local"))))
                .andExpect(status().isOk());
    }

    @Test
    void etaMathOverStopPolyline() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String code = "GE" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Route route = newRoute(code);
        // ~1.11 km apart each, heading north
        addStop(route, "Alpha", 1, "30.000000", "31.000000");
        addStop(route, "Beta", 2, "30.010000", "31.000000");
        addStop(route, "Gamma", 3, "30.020000", "31.000000");

        LocalDate day = LocalDate.now().plusDays(35);
        UUID tripId = scheduleTrip(admin, route.getId(), bus("BUS-004").getId(),
                newDriver("GE").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");

        // trail: Alpha (-120s) -> halfway (-60s) -> near Beta (now): ~60 km/h measured
        insertPoint(tripId, bus("BUS-004").getId(), "30.000000", "31.000000", -120);
        insertPoint(tripId, bus("BUS-004").getId(), "30.005000", "31.000000", -60);
        insertPoint(tripId, bus("BUS-004").getId(), "30.009000", "31.000000", 0);

        MvcResult eta = mockMvc.perform(get("/api/routes/" + route.getId() + "/eta")
                        .param("tripId", tripId.toString())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        var stops = jsonNode(eta).path("data").path("stops");
        assertEquals(3, stops.size());
        // nearest = Beta: passed Alpha shows 0, Beta/Gamma ahead and increasing
        double alpha = stops.path(0).path("etaMinutes").asDouble();
        double beta = stops.path(1).path("etaMinutes").asDouble();
        double gamma = stops.path(2).path("etaMinutes").asDouble();
        assertEquals(0.0, alpha);
        assertTrue(beta > 0 && beta < 5.0, "beta eta was " + beta);
        assertTrue(gamma > beta, "gamma eta was " + gamma);
        assertEquals("HIGH", stops.path(1).path("confidence").asText());

        // trip without fixes: null ETAs, LOW confidence
        UUID idle = scheduleTrip(admin, route.getId(), bus("BUS-004").getId(),
                newDriver("GE2").getId(), day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));
        MvcResult unknown = mockMvc.perform(get("/api/routes/" + route.getId() + "/eta")
                        .param("tripId", idle.toString())
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        // trip without fixes: no ETA published (field omitted by non-null inclusion)
        var firstStop = jsonNode(unknown).path("data").path("stops").path(0).path("etaMinutes");
        assertTrue(firstStop.isNull() || firstStop.isMissingNode());
        assertEquals("LOW", jsonNode(unknown).path("data").path("stops").path(0)
                .path("confidence").asText());
    }

    @Test
    void retentionPrunesOldPoints() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(36);
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-004").getId(),
                newDriver("GR").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        tripAction(admin, tripId, "start");
        insertPoint(tripId, bus("BUS-004").getId(), "30.0", "31.0", -40 * 86400);
        insertPoint(tripId, bus("BUS-004").getId(), "30.0", "31.0", 0);

        int deleted = retentionJob.prune();
        assertTrue(deleted >= 1);
        assertEquals(1, pointRepository.countByTripId(tripId));
    }

    // ------------------------------------------------------------------ helpers

    private record DriverUser(User user, edu.uec.utms.directory.Driver driver) {}

    private DriverUser newDriverUser(String prefix) {
        User user = createUser(newEmail(prefix), DEV_PASSWORD, "Test " + prefix, "DRIVER");
        edu.uec.utms.directory.Driver driver = newDriver(prefix.toUpperCase());
        driver.setUserId(user.getId());
        driverRepository.save(driver);
        return new DriverUser(user, driver);
    }

    private Map<String, Object> fix(UUID tripId, String lat, String lng) {
        return Map.of(
                "tripId", tripId.toString(),
                "latitude", new BigDecimal(lat),
                "longitude", new BigDecimal(lng));
    }

    private void postFix(String admin, UUID tripId, String lat, String lng) throws Exception {
        mockMvc.perform(post("/api/gps/location")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(fix(tripId, lat, lng))))
                .andExpect(status().isAccepted());
    }

    private void addStop(Route route, String name, int seq, String lat, String lng) {
        RouteStop stop = new RouteStop();
        stop.setRoute(route);
        stop.setStopName(name);
        stop.setSequence(seq);
        stop.setLatitude(new java.math.BigDecimal(lat));
        stop.setLongitude(new java.math.BigDecimal(lng));
        stop.setActive(true);
        routeStopRepository.save(stop);
    }

    private void insertPoint(UUID tripId, UUID busId, String lat, String lng, long offsetSeconds) {
        TripGpsPoint point = new TripGpsPoint();
        point.setTrip(tripRepository.findById(tripId).orElseThrow());
        point.setBus(busRepository.findById(busId).orElseThrow());
        point.setLatitude(new java.math.BigDecimal(lat));
        point.setLongitude(new java.math.BigDecimal(lng));
        point.setRecordedAt(Instant.now().plusSeconds(offsetSeconds));
        pointRepository.save(point);
    }

    @Autowired
    private edu.uec.utms.routing.RouteStopRepository routeStopRepository;

    @Autowired
    private edu.uec.utms.fleet.BusRepository busRepository;
}
