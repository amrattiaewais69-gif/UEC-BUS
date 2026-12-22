package edu.uec.utms;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Public student self-registration: anonymous signup creates the STUDENT
 * account + directory profile atomically and signs the student in, ready to
 * apply. No roles field exists by design — escalation is impossible.
 */
class StudentSelfRegistrationIntegrationTest extends AbstractIntegrationTest {

    @Test
    void registerHappyPathThenApply() throws Exception {
        String email = newEmail("selfreg");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody(email, "SR-" + uniqueSuffix(), facultyEng()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andReturn();
        String token = jsonNode(result).path("data").path("accessToken").asText();
        assertEquals("[\"STUDENT\"]",
                jsonNode(result).path("data").path("user").path("roles").toString());

        // the new account owns a linked profile and can apply immediately
        mockMvc.perform(get("/api/students/me")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));
    }

    @Test
    void registerValidationAndConflicts() throws Exception {
        String email = newEmail("selfreg-dup");
        String number = "SR-" + uniqueSuffix();
        UUID faculty = facultyEng();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody(email, number, faculty))))
                .andExpect(status().isCreated());

        // duplicate email -> 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody(email, "SR-" + uniqueSuffix(), faculty))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        // duplicate student number -> 409, account rolled back (email reusable after fix)
        String clashEmail = newEmail("selfreg-clash");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody(clashEmail, number, faculty))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", clashEmail, "password", DEV_PASSWORD))))
                .andExpect(status().isUnauthorized());

        // non-university email -> 422
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody("someone@gmail.com", "SR-" + uniqueSuffix(), faculty))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMAIL_DOMAIN_INVALID"));

        // weak password -> 422
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", newEmail("selfreg-weak"),
                                "password", "short",
                                "fullName", "Weak Password",
                                "studentNumber", "SR-" + uniqueSuffix(),
                                "facultyId", faculty.toString()))))
                .andExpect(status().isUnprocessableEntity());

        // unknown faculty -> 404, no orphan account left behind
        String orphanEmail = newEmail("selfreg-orphan");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerBody(orphanEmail, "SR-" + uniqueSuffix(), UUID.randomUUID()))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", orphanEmail, "password", DEV_PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void facultiesArePublicForTheSignupForm() throws Exception {
        mockMvc.perform(get("/api/faculties"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Object> registerBody(String email, String number, UUID facultyId) {
        return Map.of(
                "email", email,
                "password", DEV_PASSWORD,
                "fullName", "Self Registered",
                "studentNumber", number,
                "facultyId", facultyId.toString(),
                "mobile", "+201000000002");
    }

    private UUID facultyEng() {
        return facultyRepository.findByCodeIgnoreCase("ENG").orElseThrow().getId();
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
