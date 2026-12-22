package edu.uec.utms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Faculties & departments reference data: transport managers manage it,
 * everyone reads it (the signup form needs it), other roles are refused.
 */
class ReferenceDataIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private edu.uec.utms.directory.FacultyRepository facultyRepository;

    private UUID facultyIdOf(String code) {
        return facultyRepository.findByCodeIgnoreCase(code).orElseThrow().getId();
    }
    @Test
    void managerManagesFaculties() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        String supervisor = loginAsDev("supervisor@utms.local");
        String code = "FC" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        MvcResult created = mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Test Faculty", "active", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andReturn();
        UUID id = UUID.fromString(jsonNode(created).path("data").path("id").asText());

        mockMvc.perform(put("/api/faculties/" + id)
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Renamed Faculty", "active", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed Faculty"));

        // duplicate code -> 409
        mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Someone Else"))))
                .andExpect(status().isConflict());

        // supervisor has no DIRECTORY_MANAGE -> 403
        mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(supervisor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "XX", "name", "Nope"))))
                .andExpect(status().isForbidden());

        // public read (signup form) sees the new faculty
        MvcResult list = mockMvc.perform(get("/api/faculties").param("q", code))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(code, jsonNode(list).path("data").path("content").path(0).path("code").asText());

        // delete the unused faculty -> 200
        mockMvc.perform(delete("/api/faculties/" + id)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk());

        // deleting a faculty with students -> 409
        UUID engId = facultyIdOf("ENG");
        mockMvc.perform(delete("/api/faculties/" + engId)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void managerManagesDepartments() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        String code = "DP" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        MvcResult created = mockMvc.perform(post("/api/departments")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Test Department", "active", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andReturn();
        UUID id = UUID.fromString(jsonNode(created).path("data").path("id").asText());

        mockMvc.perform(put("/api/departments/" + id)
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Renamed Department", "active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        // unused department deletes cleanly
        mockMvc.perform(delete("/api/departments/" + id)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk());
    }
}
