package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Platform endpoints (API.md §12): dashboard KPIs and the audit trail are
 * permission-gated, settings are readable by anyone signed in but only
 * writable by SETTINGS_MANAGE holders.
 */
class PlatformEndpointsTest extends AbstractIntegrationTest {

    private static final String FEE_KEY = "subscription.default_fee";
    /** Value documented in README/seed — always restored by this suite. */
    private static final String SEEDED_FEE = "500";

    @Test
    void dashboardAndAuditArePermissionGated() throws Exception {
        String student = loginAsDev("student1@utms.local");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", bearer(student)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/audit").header("Authorization", bearer(student)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String transport = loginAsDev("transport@utms.local");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", bearer(transport)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalBuses").isNumber())
                .andExpect(jsonPath("$.data.pendingPayments").isNumber())
                .andExpect(jsonPath("$.data.occupiedSeats").isNumber());

        String ict = loginAsDev("ict@utms.local");
        MvcResult audit = mockMvc.perform(get("/api/audit")
                        .header("Authorization", bearer(ict)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray())
                .andReturn();
        JsonNode page = jsonNode(audit).path("data");
        assertTrue(page.path("totalElements").asLong() > 0,
                "sign-ins are audited, so the trail cannot be empty");
        assertTrue(page.path("content").get(0).path("action").asText().length() > 0);
    }

    @Test
    void settingsAreReadableByEveryUserButWritableOnlyByAdmins() throws Exception {
        String student = loginAsDev("student1@utms.local");
        mockMvc.perform(get("/api/settings").header("Authorization", bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].key", hasItem(FEE_KEY)));

        mockMvc.perform(put("/api/settings")
                        .header("Authorization", bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(List.of(Map.of("key", FEE_KEY, "value", "999")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertEquals(SEEDED_FEE, fee(student), "a refused write must change nothing");

        String admin = loginAsDev("admin@utms.local");
        try {
            mockMvc.perform(put("/api/settings")
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(List.of(Map.of("key", FEE_KEY, "value", "600")))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0]").value(FEE_KEY));
            assertEquals("600", fee(admin));
        } finally {
            // restore the documented seed value even if the assertions above failed
            mockMvc.perform(put("/api/settings")
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(List.of(Map.of("key", FEE_KEY, "value", SEEDED_FEE)))))
                    .andExpect(status().isOk());
            assertEquals(SEEDED_FEE, fee(admin), "the seeded fee must be restored");
        }
    }

    private String fee(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/settings")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode setting : jsonNode(result).path("data")) {
            if (FEE_KEY.equals(setting.path("key").asText())) {
                return setting.path("value").asText();
            }
        }
        throw new AssertionError("missing setting: " + FEE_KEY);
    }
}
