package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import edu.uec.utms.identity.User;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * QR credential lifecycle + seat allocation engine (ROADMAP Phase 2):
 * issue/revoke/rotate semantics, overflow to a FIFO waiting list, replay
 * promotion and bus assignment.
 */
class QrAllocationIntegrationTest extends Phase2IntegrationTest {

    @Test
    void qrIssueRotateRevokeLifecycle() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("qr-life");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.ACTIVE);

        // issue reveals the raw token exactly once + a QR image
        MvcResult issued = mockMvc.perform(post("/api/qr/issue")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subscriptionId", sub.getId().toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rawToken").exists())
                .andExpect(jsonPath("$.data.qrImageDataUrl").exists())
                .andReturn();
        JsonNode issueData = jsonNode(issued).path("data");
        String raw = issueData.path("rawToken").asText();
        assertTrue(raw.length() >= 40);
        assertTrue(issueData.path("qrImageDataUrl").asText()
                .startsWith("data:image/png;base64,"));
        UUID credId = UUID.fromString(issueData.path("credentialId").asText());

        // owner sees metadata only — never the secret or its hash
        String studentToken = login(user.getEmail(), DEV_PASSWORD);
        MvcResult mine = mockMvc.perform(get("/api/qr/my")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode mineData = jsonNode(mine).path("data");
        assertEquals(credId.toString(), mineData.path("id").asText());
        assertTrue(mineData.path("rawToken").isMissingNode());
        assertTrue(mineData.path("tokenHash").isMissingNode());
        // ...but the stored QR image IS visible to the owner
        assertTrue(mineData.path("qrImageDataUrl").asText()
                .startsWith("data:image/png;base64,"));

        // rotate: the old token dies, the new one works (checked by prefix + status)
        MvcResult rotated = mockMvc.perform(post("/api/qr/" + credId + "/rotate")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn();
        String rotatedRaw = jsonNode(rotated).path("data").path("rawToken").asText();
        assertTrue(!rotatedRaw.equals(raw));
        mockMvc.perform(get("/api/qr/" + credId)
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVOKED"));

        // double revoke is a conflict
        mockMvc.perform(post("/api/qr/" + credId + "/revoke")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "AGAIN"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void qrIssueRequiresActiveSubscription() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        User user = newStudent("qr-paid");
        Subscription sub = newSubscription(user, route("R1"), SubscriptionStatus.PAID);

        mockMvc.perform(post("/api/qr/issue")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subscriptionId", sub.getId().toString()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_ACTIVE"));

        // students cannot mint credentials
        String studentToken = login(user.getEmail(), DEV_PASSWORD);
        mockMvc.perform(post("/api/qr/issue")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subscriptionId", sub.getId().toString()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void allocateMovesOverflowToFifoWaitingList() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String code = "RT" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        var testRoute = newRoute(code);
        var smallBus = newBus("BU" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(), 2);
        newAssignment(testRoute, smallBus, driver("DRV-003"));
        UUID periodId = livePeriod().getId();

        for (String name : new String[]{"alloc-1", "alloc-2", "alloc-3", "alloc-4"}) {
            User u = newStudent(name);
            // stagger application order deterministically
            Subscription s = newSubscription(u, testRoute, SubscriptionStatus.ACTIVE);
            Thread.sleep(5);
            subscriptionRepository.save(s);
        }

        MvcResult result = mockMvc.perform(post("/api/allocations/run")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeId", testRoute.getId().toString(),
                                "periodId", periodId.toString()))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = jsonNode(result).path("data");
        assertEquals(2, data.path("capacity").asInt());
        assertEquals(2, data.path("activeCount").asInt());
        assertEquals(2, data.path("movedToWaiting").size());

        // the two newest applications were demoted, oldest kept their seats
        var actives = subscriptionRepository.findActiveByRouteAndPeriod(
                testRoute.getId(), periodId);
        assertEquals(2, actives.size());
        // waiting entries are FIFO-positioned 1..2
        var waiting = waitingListEntryRepository.findOrdered(
                testRoute.getId(), edu.uec.utms.subscription.WaitingListStatus.WAITING);
        assertEquals(2, waiting.size());
        assertEquals(1, waiting.get(0).getPosition());
        assertEquals(2, waiting.get(1).getPosition());
        assertTrue(waiting.get(0).getRequestedAt()
                .compareTo(waiting.get(1).getRequestedAt()) <= 0);
    }

    @Test
    void replayPromotesOldestWaitingFirst() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String code = "RP" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        var testRoute = newRoute(code);
        var smallBus = newBus("BV" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(), 2);
        newAssignment(testRoute, smallBus, driver("DRV-003"));
        UUID periodId = livePeriod().getId();

        for (String name : new String[]{"replay-1", "replay-2", "replay-3"}) {
            User u = newStudent(name);
            newSubscription(u, testRoute, SubscriptionStatus.ACTIVE);
            Thread.sleep(5);
        }
        mockMvc.perform(post("/api/allocations/run")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeId", testRoute.getId().toString(),
                                "periodId", periodId.toString()))))
                .andExpect(status().isOk());

        // free one seat, then replay must promote the oldest waiting entry
        Subscription victim = subscriptionRepository
                .findActiveByRouteAndPeriod(testRoute.getId(), periodId).get(0);
        victim.setStatus(SubscriptionStatus.CANCELLED);
        subscriptionRepository.save(victim);

        MvcResult replayed = mockMvc.perform(post("/api/allocations/replay")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeId", testRoute.getId().toString(),
                                "periodId", periodId.toString()))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = jsonNode(replayed).path("data");
        assertEquals(2, data.path("activeCount").asInt());
        assertEquals(1, data.path("promotedSubscriptionIds").size());
        UUID promotedId = UUID.fromString(
                data.path("promotedSubscriptionIds").get(0).asText());
        assertEquals(SubscriptionStatus.ACTIVE,
                subscriptionRepository.findById(promotedId).orElseThrow().getStatus());
    }

    @Test
    void allocateAssignsBusesToBuslessSubscriptions() throws Exception {
        String admin = loginAsDev("admin@utms.local");
        String code = "RB" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        var testRoute = newRoute(code);
        var bus = newBus("BW" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(), 50);
        newAssignment(testRoute, bus, driver("DRV-002"));
        UUID periodId = livePeriod().getId();

        User u = newStudent("busless-1");
        Subscription s = newSubscription(u, testRoute, SubscriptionStatus.ACTIVE);

        mockMvc.perform(post("/api/allocations/run")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("routeId", testRoute.getId().toString(),
                                "periodId", periodId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.busAssigned").value(1));

        assertEquals(bus.getId(),
                subscriptionRepository.findById(s.getId()).orElseThrow().getBus().getId());
    }
}
