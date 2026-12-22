package edu.uec.utms;

import edu.uec.utms.identity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Directory & fleet CRUD write paths (ROADMAP 1.7/1.8): manager happy path,
 * duplicate/conflict handling, search with a real query string, cascading
 * deletes, and the 401/403 lines for anonymous and student callers.
 */
class DirectoryFleetCrudIntegrationTest extends AbstractIntegrationTest {

    // ------------------------------------------------- reference data (1.7)
    @Test
    void facultyAndDepartmentCrudIsManagerOnlyAndConflictSafe() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User student = newStudent("crud-student");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String code = "TC" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        // RBAC: students and anonymous callers cannot write reference data
        mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "NO", "name", "Nope"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post("/api/faculties")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "NO", "name", "Nope"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // create → 201
        MvcResult created = mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Test Faculty CRUD"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andReturn();
        UUID facultyId = UUID.fromString(jsonNode(created).path("data").path("id").asText());

        // duplicate code → 409 DUPLICATE_RESOURCE
        mockMvc.perform(post("/api/faculties")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Someone Else"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));

        // update → 200 with the new name
        mockMvc.perform(put("/api/faculties/" + facultyId)
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Renamed Faculty", "active", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed Faculty"));

        // list search with a real query string hits the row (q non-null path)
        mockMvc.perform(get("/api/faculties").param("q", code)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", hasItem(facultyId.toString())));

        // departments: create + rename
        MvcResult dept = mockMvc.perform(post("/api/departments")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Test Department CRUD"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deptId = UUID.fromString(jsonNode(dept).path("data").path("id").asText());
        mockMvc.perform(put("/api/departments/" + deptId)
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "Renamed Department"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed Department"));
    }

    // -------------------------------------------- fleet & routing (1.8)
    @Test
    void busRouteAndStopLifecycleWorksForManagers() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User student = newStudent("fleet-student");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String busNumber = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String routeCode = "TR" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        // ---- bus: create → search → update → delete → 404
        mockMvc.perform(post("/api/buses")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busNumber", "X1", "capacity", 30,
                                "status", "AVAILABLE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MvcResult bus = mockMvc.perform(post("/api/buses")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busNumber", busNumber, "plateNumber", "TRN-9999",
                                "capacity", 40, "status", "AVAILABLE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.busNumber").value(busNumber))
                .andReturn();
        UUID busId = UUID.fromString(jsonNode(bus).path("data").path("id").asText());

        mockMvc.perform(get("/api/buses").param("q", busNumber)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", hasItem(busId.toString())));

        mockMvc.perform(put("/api/buses/" + busId)
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busNumber", busNumber, "plateNumber", "TRN-9999",
                                "capacity", 44, "status", "MAINTENANCE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.capacity").value(44));

        // ---- route + stops: create route, add two stops, search, cascade delete
        MvcResult route = mockMvc.perform(post("/api/routes")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeCode", routeCode, "routeName", "Test CRUD Route",
                                "origin", "GATE A", "destination", "CAMPUS",
                                "arrivalTime", "07:30", "durationMinutes", 45,
                                "direction", "MORNING_TO_UNIVERSITY"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.routeCode").value(routeCode))
                .andReturn();
        UUID routeId = UUID.fromString(jsonNode(route).path("data").path("id").asText());

        mockMvc.perform(post("/api/routes/" + routeId + "/stops")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("stopName", "Stop One", "latitude", 30.01,
                                "longitude", 31.2, "sequence", 1))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/routes/" + routeId + "/stops")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("stopName", "Stop Two", "latitude", 30.02,
                                "longitude", 31.21, "sequence", 2,
                                "expectedPickupTime", "07:45"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/routes/" + routeId + "/stops")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get("/api/routes").param("q", routeCode)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", hasItem(routeId.toString())));

        // invalid payload → 422 (bean validation), not 500
        mockMvc.perform(post("/api/routes")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeCode", "BAD", "routeName", "Missing fields"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // ---- deletes: route first (owned stops go with it), then the bus
        mockMvc.perform(delete("/api/routes/" + routeId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/routes/" + routeId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/buses/" + busId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/buses/" + busId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound());
    }
}
