package edu.uec.utms;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Self-service password change (production admin hardening): authenticated
 * users rotate their own secret with current-password proof; wrong current
 * and weak candidates are rejected, and the old secret dies immediately.
 */
class PasswordChangeIntegrationTest extends AbstractIntegrationTest {

    private static final String NEW_PASSWORD = "N3w!Passw0rd-ok";

    @Test
    void anonymousChangeIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/password/change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "currentPassword", DEV_PASSWORD,
                                "newPassword", NEW_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void changeSucceedsAndOldSecretDiesImmediately() throws Exception {
        String email = newEmail("pwdchange");
        createUser(email, DEV_PASSWORD, "Password Changer", "STUDENT");
        String token = login(email, DEV_PASSWORD);

        mockMvc.perform(post("/api/auth/password/change")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "currentPassword", DEV_PASSWORD,
                                "newPassword", NEW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // new secret works, old secret is dead
        login(email, NEW_PASSWORD);
        loginAttempt(email, DEV_PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void wrongCurrentPasswordLeavesSecretUntouched() throws Exception {
        String email = newEmail("pwdchange-wrong");
        createUser(email, DEV_PASSWORD, "Wrong Current", "STUDENT");
        String token = login(email, DEV_PASSWORD);

        mockMvc.perform(post("/api/auth/password/change")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "currentPassword", "not-the-current-one!",
                                "newPassword", NEW_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        // original secret still works
        login(email, DEV_PASSWORD);
    }

    @Test
    void weakCandidatesAreRejected() throws Exception {
        String email = newEmail("pwdchange-weak");
        createUser(email, DEV_PASSWORD, "Weak Candidate", "STUDENT");
        String token = login(email, DEV_PASSWORD);

        // too short (bean validation) and policy-weak (no upper/symbol)
        for (String weak : new String[]{"short", "lowercaseonly1"}) {
            mockMvc.perform(post("/api/auth/password/change")
                            .header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "currentPassword", DEV_PASSWORD,
                                    "newPassword", weak))))
                    .andExpect(status().isUnprocessableEntity());
        }

        login(email, DEV_PASSWORD);
    }

    // -------------------------------------------------------------- helpers
    private org.springframework.test.web.servlet.ResultActions loginAttempt(
            String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", password))));
    }
}
