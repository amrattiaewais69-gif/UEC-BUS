package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Authentication + RBAC + IDOR behaviour (SECURITY.md §2-§3):
 * anonymous requests, credential failures, lockout, immediate revocation,
 * the refresh/CSRF/logout rotation flow and per-owner data scoping.
 */
class AuthRbacIntegrationTest extends AbstractIntegrationTest {

    private static final String REFRESH_COOKIE = "utms_rt";

    @Autowired private SubscriptionPeriodRepository periodRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;

    // --------------------------------------------------------- authentication
    @Test
    void anonymousRequestsAreUnauthenticated() throws Exception {
        for (String uri : List.of("/api/auth/me", "/api/users", "/api/roles",
                "/api/subscriptions", "/api/payments", "/api/dashboard/summary",
                "/api/audit", "/api/settings", "/api/students", "/api/routes")) {
            mockMvc.perform(get(uri))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
    }

    @Test
    void badPasswordAndUnknownEmailFailTheSameWay() throws Exception {
        loginAttempt("admin@utms.local", "definitely-not-the-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        loginAttempt("nobody-" + UUID.randomUUID() + "@utms.local", "whatever")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void accountLocksAfterFiveFailedAttempts() throws Exception {
        String email = newEmail("lockout");
        createUser(email, DEV_PASSWORD, "Lockout Target", "STUDENT");

        for (int i = 0; i < 5; i++) {
            loginAttempt(email, "wrong-attempt-" + i)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
        // the account is now locked: even the correct password is refused
        loginAttempt(email, DEV_PASSWORD)
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void disabledAccountLosesAccessImmediately() throws Exception {
        String email = newEmail("disabled");
        User user = createUser(email, DEV_PASSWORD, "Disabled Target", "STUDENT");
        String token = login(email, DEV_PASSWORD); // works while enabled

        user.setEnabled(false);
        userRepository.saveAndFlush(user);

        // still-valid access token: principal can no longer be loaded -> anonymous
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        loginAttempt(email, DEV_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void revokingRolesTakesEffectOnTheVeryNextRequest() throws Exception {
        User tempAdmin = createUser(newEmail("temp-admin"), DEV_PASSWORD,
                "Temp Admin", "SUPER_ADMIN");
        String token = login(tempAdmin.getEmail(), DEV_PASSWORD);
        String adminToken = loginAsDev("admin@utms.local");

        mockMvc.perform(get("/api/users").header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        // an administrator strips the account down to a permission-less role
        mockMvc.perform(put("/api/users/" + tempAdmin.getId())
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", List.of("STUDENT")))))
                .andExpect(status().isOk());

        // the very next request on the same bearer token is already refused:
        // authorities are re-read from the database, never taken from the JWT
        mockMvc.perform(get("/api/users").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    // ------------------------------------------------------------ RBAC matrix
    @Test
    void studentTokenReachesItsOwnDataAndNothingElse() throws Exception {
        User student = newStudent("rbac");
        String token = login(student.getEmail(), DEV_PASSWORD);

        for (String uri : List.of("/api/auth/me", "/api/subscriptions/me",
                "/api/transport/applications/me", "/api/students/me",
                "/api/settings", "/api/routes", "/api/buses")) {
            mockMvc.perform(get(uri).header("Authorization", bearer(token)))
                    .andExpect(status().isOk());
        }

        for (String uri : List.of("/api/users", "/api/roles", "/api/subscriptions",
                "/api/payments", "/api/dashboard/summary", "/api/audit", "/api/students")) {
            mockMvc.perform(get(uri).header("Authorization", bearer(token)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        mockMvc.perform(post("/api/transport/applications/" + UUID.randomUUID() + "/approve")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of())))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/settings")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(List.of())))
                .andExpect(status().isForbidden());
    }

    @Test
    void paymentAndApplicationDutiesDoNotOverlap() throws Exception {
        String accounting = loginAsDev("accounting@utms.local");
        String supervisor = loginAsDev("supervisor@utms.local");

        // accounting may confirm payments but never review applications
        mockMvc.perform(post("/api/transport/applications/" + UUID.randomUUID() + "/approve")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of())))
                .andExpect(status().isForbidden());

        // the transport supervisor reviews applications but never confirms payments
        mockMvc.perform(post("/api/payments/" + UUID.randomUUID() + "/confirm")
                        .header("Authorization", bearer(supervisor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", 500))))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------- refresh / CSRF / logout
    @Test
    void refreshRotationRequiresCsrfHeaderAndLogoutKillsTheFamily() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "student1@utms.local",
                                "password", DEV_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        var original = loginResult.getResponse().getCookie(REFRESH_COOKIE);
        assertNotNull(original, "login must issue the refresh cookie");
        assertFalse(original.getValue().isBlank());

        // cookie-based refresh without the CSRF header is refused, nothing rotates
        mockMvc.perform(post("/api/auth/refresh").cookie(original))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(original))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        var rotated = refreshed.getResponse().getCookie(REFRESH_COOKIE);
        assertNotNull(rotated);
        assertNotEquals(original.getValue(), rotated.getValue(),
                "refresh must rotate the cookie value");

        String rotatedAccess = jsonNode(refreshed).path("data").path("accessToken").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(rotatedAccess)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").cookie(rotated))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/logout")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(rotated))
                .andExpect(status().isNoContent());

        // replaying the current or the superseded token is dead
        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(rotated))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(original))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    // ------------------------------------------------------------------- IDOR
    @Test
    void subscriptionsAreScopedToTheirOwner() throws Exception {
        User owner = newStudent("idor-owner");
        User other = newStudent("idor-other");
        Subscription mine = newSubscription(owner);
        Subscription theirs = newSubscription(other);

        String token = login(owner.getEmail(), DEV_PASSWORD);

        MvcResult list = mockMvc.perform(get("/api/subscriptions/me")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", hasItem(mine.getId().toString())))
                .andExpect(jsonPath("$.data[*].id", not(hasItem(theirs.getId().toString()))))
                .andReturn();
        JsonNode rows = jsonNode(list).path("data");
        assertTrue(rows.isArray() && rows.size() >= 1);
        String myStudentId = studentIdOf(owner);
        for (JsonNode row : rows) {
            assertEquals(myStudentId, row.path("studentId").asText(),
                    "/me must only ever return the caller's own subscriptions");
        }

        // another student's records are unreachable by id (no permission to read them)
        mockMvc.perform(get("/api/subscriptions/" + theirs.getId())
                        .header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/payments/" + UUID.randomUUID())
                        .header("Authorization", bearer(token)))
                .andExpect(status().isForbidden());

        // cancelling someone else's subscription is refused and changes nothing
        mockMvc.perform(post("/api/subscriptions/" + theirs.getId() + "/cancel")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "not mine"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertEquals(SubscriptionStatus.PENDING_PAYMENT,
                subscriptionRepository.findById(theirs.getId()).orElseThrow().getStatus());

        // the owner may cancel their own (still pending) subscription
        mockMvc.perform(post("/api/subscriptions/" + mine.getId() + "/cancel")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "changed my mind"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    // -------------------------------------------------------------- helpers
    private ResultActions loginAttempt(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", password))));
    }

    private Subscription newSubscription(User owner) {
        SubscriptionPeriod period = periodRepository.findAll().stream()
                .filter(SubscriptionPeriod::isActive).findFirst().orElseThrow();
        Route route = routeRepository.findAll().stream()
                .filter(Route::isActive).findFirst().orElseThrow();
        Subscription subscription = new Subscription();
        subscription.setStudent(studentRepository.findByUserId(owner.getId()).orElseThrow());
        subscription.setSubscriptionPeriod(period);
        subscription.setRoute(route);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setStartDate(period.getStartDate());
        subscription.setEndDate(period.getEndDate());
        return subscriptionRepository.save(subscription);
    }

    private String studentIdOf(User owner) {
        return studentRepository.findByUserId(owner.getId()).orElseThrow().getId().toString();
    }
}
