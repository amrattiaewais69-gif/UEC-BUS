package edu.uec.utms;

import edu.uec.utms.identity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Trip lifecycle (ROADMAP Phase 2): schedule → start → depart → arrive →
 * complete, cancel/reassign rules, driver scoping and the 401/403 lines.
 */
class TripLifecycleIntegrationTest extends Phase2IntegrationTest {

    @Test
    void fullLifecycleHappyPath() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                newDriver("LC").getId(), LocalDate.now().plusDays(1),
                "MORNING_TO_UNIVERSITY", Instant.now().plusSeconds(3600));

        tripAction(admin, tripId, "start");
        assertTripStatus(admin, tripId, "BOARDING");
        tripAction(admin, tripId, "depart");
        assertTripStatus(admin, tripId, "IN_PROGRESS");
        tripAction(admin, tripId, "arrive");
        assertTripStatus(admin, tripId, "ARRIVED");
        tripAction(admin, tripId, "complete");

        MvcResult done = mockMvc.perform(get("/api/trips/" + tripId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.actualEnd").exists())
                .andReturn();
        assertEquals("COMPLETED", jsonNode(done).path("data").path("status").asText());
    }

    @Test
    void invalidTransitionsAreRejected() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                newDriver("IT").getId(), LocalDate.now().plusDays(2),
                "MORNING_TO_UNIVERSITY", Instant.now().plusSeconds(3600));

        // depart straight from SCHEDULED -> 409
        mockMvc.perform(post("/api/trips/" + tripId + "/depart")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // complete from BOARDING -> 409
        tripAction(admin, tripId, "start");
        mockMvc.perform(post("/api/trips/" + tripId + "/complete")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // terminal state is final
        tripAction(admin, tripId, "cancel");
        mockMvc.perform(post("/api/trips/" + tripId + "/start")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void driverOperatesOwnTripsOnly() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String driverToken = loginAsDev("driver@utms.local");
        String supervisorToken = loginAsDev("supervisor@utms.local");
        LocalDate day = LocalDate.now().plusDays(3);

        UUID ownTrip = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                driver("DRV-001").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));
        UUID otherTrip = scheduleTrip(admin, route("R1").getId(), bus("BUS-002").getId(),
                driver("DRV-002").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(7200));

        // own trip -> 200
        mockMvc.perform(post("/api/trips/" + ownTrip + "/start")
                        .header("Authorization", bearer(driverToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BOARDING"));

        // someone else's trip -> 403
        mockMvc.perform(post("/api/trips/" + otherTrip + "/start")
                        .header("Authorization", bearer(driverToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // supervisor has TRIP_OPERATE but no driver profile -> 403
        mockMvc.perform(post("/api/trips/" + ownTrip + "/depart")
                        .header("Authorization", bearer(supervisorToken)))
                .andExpect(status().isForbidden());

        // driver dashboard only shows own trips
        mockMvc.perform(get("/api/trips/my-trips").param("date", day.toString())
                        .header("Authorization", bearer(driverToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", hasItem(ownTrip.toString())));
    }

    @Test
    void scheduleValidationRules() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(4);
        Instant start = Instant.now().plusSeconds(3600);

        scheduleTrip(admin, route("R2").getId(), bus("BUS-003").getId(),
                driver("DRV-003").getId(), day, "MORNING_TO_UNIVERSITY", start);

        // exact duplicate schedule (no driver, so only the unique index can fire) -> 409
        Map<String, Object> dup = scheduleBody(route("R2").getId(), bus("BUS-003").getId(),
                null, day, "MORNING_TO_UNIVERSITY", start);
        mockMvc.perform(post("/api/trips")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(dup)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        // same driver, same date, same direction, different time -> 409 (double booking)
        Map<String, Object> clash = scheduleBody(route("R2").getId(), bus("BUS-004").getId(),
                driver("DRV-003").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(9000));
        mockMvc.perform(post("/api/trips")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(clash)))
                .andExpect(status().isConflict());

        // same driver, same date, opposite direction -> allowed (morning/evening independence)
        scheduleTrip(admin, route("R3").getId(), bus("BUS-004").getId(),
                driver("DRV-003").getId(), day, "RETURN_FROM_UNIVERSITY",
                Instant.now().plusSeconds(20000));

        // BIDIRECTIONAL trips are rejected -> 422
        Map<String, Object> bidi = scheduleBody(route("R2").getId(), bus("BUS-003").getId(),
                null, day, "BIDIRECTIONAL", Instant.now().plusSeconds(30000));
        mockMvc.perform(post("/api/trips")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(bidi)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void cancelAndReassignRules() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        LocalDate day = LocalDate.now().plusDays(5);

        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-004").getId(),
                null, day, "MORNING_TO_UNIVERSITY", Instant.now().plusSeconds(3600));
        // reassign while SCHEDULED -> 200
        UUID rcDriver = newDriver("RC").getId();
        mockMvc.perform(post("/api/trips/" + tripId + "/reassign")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busId", bus("BUS-001").getId().toString(),
                                "driverId", rcDriver.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.busNumber").value("BUS-001"))
                .andExpect(jsonPath("$.data.driverName").value("Test Driver RC"));

        // reassign after start -> 409
        tripAction(admin, tripId, "start");
        mockMvc.perform(post("/api/trips/" + tripId + "/reassign")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busId", bus("BUS-002").getId().toString()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // cancel records reason
        mockMvc.perform(post("/api/trips/" + tripId + "/cancel")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "LOW_DEMAND", "note", "Only 3 riders"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("LOW_DEMAND"));
    }

    @Test
    void tripReadIsMonitorOnly() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User student = newStudent("trip-read");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        LocalDate day = LocalDate.now().plusDays(6);

        UUID tripId = scheduleTrip(admin, route("R1").getId(), bus("BUS-001").getId(),
                driver("DRV-001").getId(), day, "MORNING_TO_UNIVERSITY",
                Instant.now().plusSeconds(3600));

        // supervisor monitors -> 200
        String supervisor = loginAsDev("supervisor@utms.local");
        mockMvc.perform(get("/api/trips").param("date", day.toString())
                        .header("Authorization", bearer(supervisor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", hasItem(tripId.toString())));

        // student has no monitor permission -> 403, anonymous -> 401
        mockMvc.perform(get("/api/trips/" + tripId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/trips/" + tripId))
                .andExpect(status().isUnauthorized());

        // student cannot schedule -> 403
        Map<String, Object> body = scheduleBody(route("R1").getId(), bus("BUS-001").getId(),
                null, day, "MORNING_TO_UNIVERSITY", Instant.now().plusSeconds(8000));
        mockMvc.perform(post("/api/trips")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers

    private void assertTripStatus(String token, UUID tripId, String expected) throws Exception {
        mockMvc.perform(get("/api/trips/" + tripId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(expected));
    }

    private Map<String, Object> scheduleBody(UUID routeId, UUID busId, UUID driverId,
                                             LocalDate date, String direction, Instant start) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("routeId", routeId.toString());
        body.put("busId", busId.toString());
        if (driverId != null) {
            body.put("driverId", driverId.toString());
        }
        body.put("tripDate", date.toString());
        body.put("direction", direction);
        body.put("scheduledStart", start.toString());
        return body;
    }
}
