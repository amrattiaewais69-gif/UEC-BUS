package edu.uec.utms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Student onboarding (admin-driven): an admin creates the login account, then
 * the directory profile with the same email. The profile auto-links to the
 * account, so the student can sign in and submit a transport application with
 * no manual id wiring — regardless of creation order.
 */
class StudentOnboardingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private edu.uec.utms.routing.RouteStopRepository routeStopRepository;

    @Autowired
    private edu.uec.utms.subscription.SubscriptionPeriodRepository periodRepository;

    @Autowired
    private edu.uec.utms.routing.RouteRepository routeRepository;

    @Test
    void profileCreatedAfterAccountIsLinkedByEmail() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String email = newEmail("onboard-after");

        createAccount(admin, email);
        UUID profileId = createProfile(admin, email, "ONB-" + uniqueSuffix());

        // the student can sign in and immediately apply (profile resolved by link)
        String studentToken = login(email, DEV_PASSWORD);
        submitApplication(studentToken);

        // link visible through the owner-scoped profile endpoint
        MvcResult me = mockMvc.perform(get("/api/students/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(profileId.toString(), jsonNode(me).path("data").path("id").asText());
    }

    @Test
    void profileCreatedBeforeAccountLinksOnUpdate() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String email = newEmail("onboard-before");
        String number = "ONB-" + uniqueSuffix();

        // profile first (no account exists yet) — stays unlinked
        UUID profileId = createProfile(admin, email, number);
        // account second, then any profile edit backfills the link
        createAccount(admin, email);
        mockMvc.perform(put("/api/students/" + profileId)
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(profileBody(email, number, "Onboard Before Edit"))))
                .andExpect(status().isOk());

        String studentToken = login(email, DEV_PASSWORD);
        submitApplication(studentToken);
    }

    // ------------------------------------------------------------------ helpers

    private void createAccount(String admin, String email) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", email,
                                "displayName", "Onboard Student",
                                "password", DEV_PASSWORD,
                                "roles", List.of("STUDENT")))))
                .andExpect(status().isCreated());
    }

    private Map<String, Object> profileBody(String email, String number, String name) {
        UUID facultyId = facultyRepository.findByCodeIgnoreCase("ENG").orElseThrow().getId();
        return Map.of(
                "studentNumber", number,
                "fullName", name,
                "facultyId", facultyId.toString(),
                "mobile", "+201000000001",
                "email", email,
                "active", true);
    }

    private UUID createProfile(String admin, String email, String number) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/students")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(profileBody(email, number, "Onboard Student"))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(jsonNode(result).path("data").path("id").asText());
    }

    private void submitApplication(String studentToken) throws Exception {
        UUID periodId = periodOfLive();
        UUID routeId = routeOfR1();
        UUID stopId = routeStopRepository.findByRouteIdOrderBySequenceAsc(routeId)
                .stream().findFirst().orElseThrow().getId();
        mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "periodId", periodId.toString(),
                                "routeId", routeId.toString(),
                                "pickupPointId", stopId.toString()))))
                .andExpect(status().isCreated());
    }

    private UUID periodOfLive() {
        return periodRepository.findByActiveTrueOrderByStartDateDesc()
                .stream().findFirst().orElseThrow().getId();
    }

    private UUID routeOfR1() {
        return routeRepository.findByRouteCodeIgnoreCase("R1").orElseThrow().getId();
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
