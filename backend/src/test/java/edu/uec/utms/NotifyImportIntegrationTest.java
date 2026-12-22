package edu.uec.utms;

import edu.uec.utms.identity.User;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Notification history + CSV bulk import (ROADMAP Phase 4): payment
 * confirmations land in the owner's history; imports preview without writing
 * and commit valid rows while skipping the rest with reasons.
 */
class NotifyImportIntegrationTest extends Phase2IntegrationTest {

    @Test
    void paymentConfirmationLandsInOwnerHistory() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String accounting = loginAsDev("accounting@utms.local");
        User user = newStudent("notif-pay");

        // an ACTIVE subscription's payment: drive approve on a fresh PENDING application
        User payer = newStudent("notif-payer");
        String payerToken = login(payer.getEmail(), DEV_PASSWORD);
        MvcResult app = mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(payerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "periodId", livePeriod().getId().toString(),
                                "routeId", route("R1").getId().toString(),
                                "pickupPointId", firstStopOf("R1").toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID applicationId = UUID.fromString(jsonNode(app).path("data").path("id").asText());
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(loginAsDev("transport@utms.local")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pickupPointId", firstStopOf("R1").toString()))))
                .andExpect(status().isOk());
        Subscription approved = subscriptionRepository.findByUserId(payer.getId())
                .stream().findFirst().orElseThrow();
        UUID paymentId = paymentRepo().findBySubscriptionId(approved.getId()).orElseThrow().getId();
        mockMvc.perform(post("/api/payments/" + paymentId + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new java.math.BigDecimal("500.00"),
                                "reference", "REC-NOTIF-1"))))
                .andExpect(status().isOk());

        // owner history shows the confirmation (subject only, no heavy body)
        MvcResult history = mockMvc.perform(get("/api/notifications/me")
                        .header("Authorization", bearer(payerToken)))
                .andExpect(status().isOk())
                .andReturn();
        boolean found = false;
        for (var row : jsonNode(history).path("data").path("content")) {
            if ("PAYMENT_CONFIRMED".equals(row.path("templateCode").asText())) {
                found = true;
            }
            assertTrue(row.path("body").isMissingNode());
        }
        assertTrue(found, "payment confirmation missing from history");

        // another student sees none of it
        String otherToken = login(user.getEmail(), DEV_PASSWORD);
        MvcResult others = mockMvc.perform(get("/api/notifications/me")
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, jsonNode(others).path("data").path("totalElements").asInt());

        // QR issue also files history for its owner: assign bus, activate, then issue
        mockMvc.perform(put("/api/subscriptions/" + approved.getId() + "/assign")
                        .header("Authorization", bearer(loginAsDev("transport@utms.local")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "busId", bus("BUS-001").getId().toString(),
                                "pickupPointId", firstStopOf("R1").toString()))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/subscriptions/" + approved.getId() + "/status")
                        .header("Authorization", bearer(loginAsDev("transport@utms.local")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk());
        issueQr(admin, approved.getId());
        MvcResult qrHistory = mockMvc.perform(get("/api/notifications/me")
                        .header("Authorization", bearer(payerToken)))
                .andExpect(status().isOk())
                .andReturn();
        boolean qrFound = false;
        for (var row : jsonNode(qrHistory).path("data").path("content")) {
            if ("QR_ISSUED".equals(row.path("templateCode").asText())) {
                qrFound = true;
            }
        }
        assertTrue(qrFound, "QR issue missing from history");
        mockMvc.perform(get("/api/notifications/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentImportPreviewThenCommit() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String csv = """
                studentNumber,fullName,facultyCode,mobile,email,active
                IMP-001,Import One,ENG,+201000000011,imp-one-xxxx@utms.local,true
                IMP-002,Import Two,SCI,,imp-two-xxxx@utms.local,
                IMP-001,Import Dup,ENG,,imp-dup-xxxx@utms.local,true
                IMP-003,Bad Email,ENG,,not-an-email,true
                IMP-004,Bad Faculty,XXX,,imp-fac-xxxx@utms.local,true
                """;

        // preview validates everything and writes nothing
        long before = studentRepository.count();
        MvcResult preview = mockMvc.perform(multipart("/api/imports/students/preview")
                        .file(csvFile("students.csv", csv))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        var previewData = jsonNode(preview).path("data");
        assertEquals(5, previewData.path("total").asInt());
        assertEquals(2, previewData.path("valid").asInt());
        assertEquals(3, previewData.path("invalid").asInt());
        assertEquals(before, studentRepository.count());

        // commit persists the valid rows, skips the rest with reasons
        MvcResult commit = mockMvc.perform(multipart("/api/imports/students/commit")
                        .file(csvFile("students.csv", csv))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, jsonNode(commit).path("data").path("created").asInt());
        assertEquals(3, jsonNode(commit).path("data").path("skipped").asInt());
        assertEquals(before + 2, studentRepository.count());

        // second commit: everything is a duplicate now
        MvcResult again = mockMvc.perform(multipart("/api/imports/students/commit")
                        .file(csvFile("students.csv", csv))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, jsonNode(again).path("data").path("created").asInt());
        assertEquals(5, jsonNode(again).path("data").path("skipped").asInt());

        // imported students self-register later and auto-link by email
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "imp-one-xxxx@utms.local",
                                "password", DEV_PASSWORD,
                                "fullName", "Import One",
                                "studentNumber", "IMP-001-OTHER",
                                "facultyId", facultyRepository.findByCodeIgnoreCase("ENG")
                                        .orElseThrow().getId().toString()))))
                .andExpect(status().isConflict())
                .andReturn();
        assertEquals("DUPLICATE_RESOURCE",
                jsonNode(registered).path("code").asText());
    }

    @Test
    void busRouteAndEmployeeImports() throws Exception {
        String admin = loginAsDev("admin@utms.local");

        String buses = """
                busNumber,plateNumber,capacity,driverNumber,gpsDeviceId,active
                BUS-IMP1,EG-IMP-01,40,,gps-imp-1,true
                BUS-IMP2,,0,,,
                """;
        MvcResult busPreview = mockMvc.perform(multipart("/api/imports/buses/preview")
                        .file(csvFile("buses.csv", buses))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, jsonNode(busPreview).path("data").path("valid").asInt());
        assertEquals(1, jsonNode(busPreview).path("data").path("invalid").asInt());
        MvcResult busCommit = mockMvc.perform(multipart("/api/imports/buses/commit")
                        .file(csvFile("buses.csv", buses))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, jsonNode(busCommit).path("data").path("created").asInt());
        assertTrue(busRepository.findByBusNumberIgnoreCase("BUS-IMP1").isPresent());

        String routes = """
                routeCode,routeName,origin,destination,arrivalTime,durationMinutes,direction
                RX-IMP,Import Route,A,B,07:30,45,MORNING_TO_UNIVERSITY
                RX-BAD,Bad Route,A,B,25:00,45,
                """;
        MvcResult routeCommit = mockMvc.perform(multipart("/api/imports/routes/commit")
                        .file(csvFile("routes.csv", routes))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, jsonNode(routeCommit).path("data").path("created").asInt());
        assertTrue(routeRepository.findByRouteCodeIgnoreCase("RX-IMP").isPresent());

        // employees need a real department code
        String deptCode = departmentRepository.findAll().stream().findFirst()
                .orElseThrow().getCode();
        String employees = """
                employeeNumber,fullName,departmentCode,mobile,email,transportEligible,active
                EMP-IMP1,Import Emp,%s,,emp-imp1-xxxx@utms.local,true,true
                """.formatted(deptCode);
        MvcResult empCommit = mockMvc.perform(multipart("/api/imports/employees/commit")
                        .file(csvFile("employees.csv", employees))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, jsonNode(empCommit).path("data").path("created").asInt());

        // students cannot import (RBAC) and empty files are rejected
        User student = newStudent("imp-denied");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        mockMvc.perform(multipart("/api/imports/students/preview")
                        .file(csvFile("students.csv", "studentNumber\nIMP-X\n"))
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/imports/students/preview")
                        .file(csvFile("empty.csv", "studentNumber,fullName\n"))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isUnprocessableEntity());
    }

    // ------------------------------------------------------------------ helpers

    private MockMultipartFile csvFile(String name, String content) {
        return new MockMultipartFile("file", name, "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private UUID firstStopOf(String routeCode) {
        return routeStopRepository.findByRouteIdOrderBySequenceAsc(
                        routeRepository.findByRouteCodeIgnoreCase(routeCode).orElseThrow().getId())
                .stream().findFirst().orElseThrow().getId();
    }

    @Autowired
    private edu.uec.utms.routing.RouteStopRepository routeStopRepository;

    @Autowired
    private edu.uec.utms.subscription.PaymentRepository paymentRepository;

    @Autowired
    private edu.uec.utms.directory.DepartmentRepository departmentRepository;

    private edu.uec.utms.subscription.PaymentRepository paymentRepo() {
        return paymentRepository;
    }
}
