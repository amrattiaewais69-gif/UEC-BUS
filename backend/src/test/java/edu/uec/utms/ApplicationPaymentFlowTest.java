package edu.uec.utms;

import com.fasterxml.jackson.databind.JsonNode;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.subscription.Payment;
import edu.uec.utms.subscription.PaymentRepository;
import edu.uec.utms.subscription.PaymentStatus;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The Phase 1 money path end to end (API.md §6-§9):
 * submit → approve (subscription PENDING_PAYMENT + payment UNVERIFIED) →
 * accounting confirms (PAID) → assign bus + pickup → activate,
 * plus every illegal transition along the way.
 */
class ApplicationPaymentFlowTest extends AbstractIntegrationTest {

    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private SubscriptionPeriodRepository periodRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private BusRepository busRepository;

    private record Fixture(UUID periodId, UUID routeId, UUID stopId, UUID busId) {}

    @Test
    void submitApprovePayAssignActivateLifecycle() throws Exception {
        Fixture fixture = fixture();
        User student = newStudent("lifecycle");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String transportToken = loginAsDev("transport@utms.local");
        String accountingToken = loginAsDev("accounting@utms.local");

        UUID applicationId = submitApplication(studentToken, fixture);

        // 1. transport approves -> PENDING_PAYMENT subscription, UNVERIFIED payment
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notes", "seat approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notes", "again"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        Subscription subscription = onlySubscriptionOf(student);
        assertEquals(SubscriptionStatus.PENDING_PAYMENT, subscription.getStatus());
        Payment payment = paymentRepository.findBySubscriptionId(subscription.getId())
                .orElseThrow(() -> new AssertionError("approval must create a payment"));
        assertEquals(PaymentStatus.UNVERIFIED, payment.getStatus());
        BigDecimal fee = currentFee(studentToken);
        assertEquals(0, fee.compareTo(payment.getAmount()),
                "the payment amount must come from the subscription.default_fee setting");

        // 2. accounting confirms -> payment PAID, subscription PAID
        mockMvc.perform(post("/api/payments/" + payment.getId() + "/confirm")
                        .header("Authorization", bearer(accountingToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", fee, "reference", "REC-2026-0001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.reference").value("REC-2026-0001"));
        assertEquals(SubscriptionStatus.PAID,
                subscriptionRepository.findById(subscription.getId()).orElseThrow().getStatus());

        mockMvc.perform(post("/api/payments/" + payment.getId() + "/confirm")
                        .header("Authorization", bearer(accountingToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", fee))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_CONFIRMED"));

        // 3. activation is blocked until a bus and a pickup point are assigned
        mockMvc.perform(put("/api/subscriptions/" + subscription.getId() + "/status")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(put("/api/subscriptions/" + subscription.getId() + "/assign")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("busId", fixture.busId(),
                                "pickupPointId", fixture.stopId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.busId").value(fixture.busId().toString()))
                .andExpect(jsonPath("$.data.pickupPointId").value(fixture.stopId().toString()));

        // 4. now it may become ACTIVE, and ACTIVE cannot slide back to PAID
        mockMvc.perform(put("/api/subscriptions/" + subscription.getId() + "/status")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.activatedAt").isNotEmpty());

        mockMvc.perform(put("/api/subscriptions/" + subscription.getId() + "/status")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "PAID"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // the student's own view ends up showing exactly this subscription
        mockMvc.perform(get("/api/subscriptions/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"));
    }

    @Test
    void rejectedPaymentCannotBeConfirmedOrRejectedTwice() throws Exception {
        Fixture fixture = fixture();
        User student = newStudent("pay-reject");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String transportToken = loginAsDev("transport@utms.local");
        String accountingToken = loginAsDev("accounting@utms.local");

        UUID applicationId = submitApplication(studentToken, fixture);
        approve(applicationId, transportToken, fixture);
        Payment payment = paymentRepository
                .findBySubscriptionId(onlySubscriptionOf(student).getId()).orElseThrow();

        mockMvc.perform(post("/api/payments/" + payment.getId() + "/reject")
                        .header("Authorization", bearer(accountingToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notes", "receipt could not be traced"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        // a rejected receipt must be paid again, never confirmed directly
        mockMvc.perform(post("/api/payments/" + payment.getId() + "/confirm")
                        .header("Authorization", bearer(accountingToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", 500))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(post("/api/payments/" + payment.getId() + "/reject")
                        .header("Authorization", bearer(accountingToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("notes", "still rejected"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void rejectedApplicationCanBeResubmitted() throws Exception {
        Fixture fixture = fixture();
        User student = newStudent("app-reject");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String transportToken = loginAsDev("transport@utms.local");

        UUID first = submitApplication(studentToken, fixture);
        mockMvc.perform(post("/api/transport/applications/" + first + "/reject")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Capacity reached on this route"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason")
                        .value("Capacity reached on this route"));

        // a rejection never creates a subscription, so the student may try again
        assertTrue(subscriptionRepository.findByUserId(student.getId()).isEmpty(),
                "a rejected application must not create a subscription");
        submitApplication(studentToken, fixture);

        mockMvc.perform(get("/api/transport/applications/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void approvalRequiresAPickupPoint() throws Exception {
        Fixture fixture = fixture();
        User student = newStudent("no-pickup");
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        String transportToken = loginAsDev("transport@utms.local");

        MvcResult submitted = mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("periodId", fixture.periodId(),
                                "routeId", fixture.routeId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.pickupPointId").doesNotExist())
                .andReturn();
        UUID applicationId = UUID.fromString(
                jsonNode(submitted).path("data").path("id").asText());

        String emptyBody = json(java.util.Collections.emptyMap());
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emptyBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // supplying the stop at decision time completes the approval
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pickupPointId", fixture.stopId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pickupPointId").value(fixture.stopId().toString()));
    }

    // -------------------------------------------------------------- helpers
    private Fixture fixture() {
        SubscriptionPeriod period = periodRepository.findAll().stream()
                .filter(SubscriptionPeriod::isActive).findFirst().orElseThrow();
        Route route = routeRepository.findAll().stream()
                .filter(Route::isActive).findFirst().orElseThrow();
        UUID stopId = routeStopRepository.findActiveByRoute(route.getId()).stream()
                .findFirst().orElseThrow(() -> new AssertionError("route has no stops")).getId();
        Bus bus = busRepository.findAll().stream()
                .filter(Bus::isActive).findFirst().orElseThrow();
        return new Fixture(period.getId(), route.getId(), stopId, bus.getId());
    }

    private UUID submitApplication(String studentToken, Fixture fixture) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("periodId", fixture.periodId(),
                                "routeId", fixture.routeId(),
                                "pickupPointId", fixture.stopId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_TRANSPORT_REVIEW"))
                .andReturn();
        return UUID.fromString(jsonNode(result).path("data").path("id").asText());
    }

    private void approve(UUID applicationId, String transportToken, Fixture fixture)
            throws Exception {
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(transportToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pickupPointId", fixture.stopId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    private Subscription onlySubscriptionOf(User student) {
        List<Subscription> rows = subscriptionRepository.findByUserId(student.getId());
        assertEquals(1, rows.size(), "the throwaway student must own one subscription");
        assertNotNull(rows.get(0).getStatus());
        return rows.get(0);
    }

    /** Reads the configured transport fee so the flow never hardcodes a number. */
    private BigDecimal currentFee(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/settings")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode setting : jsonNode(result).path("data")) {
            if ("subscription.default_fee".equals(setting.path("key").asText())) {
                return new BigDecimal(setting.path("value").asText());
            }
        }
        throw new AssertionError("subscription.default_fee setting is missing");
    }
}
