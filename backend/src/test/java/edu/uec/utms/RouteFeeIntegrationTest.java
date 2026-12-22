package edu.uec.utms;

import edu.uec.utms.identity.User;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteDirection;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.subscription.Payment;
import edu.uec.utms.subscription.PaymentRepository;
import edu.uec.utms.subscription.PaymentStatus;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import edu.uec.utms.subscription.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Per-route subscription fees (money discipline): managers price each
 * (route x period), approvals snapshot the fee, confirmation enforces it
 * (mismatches need written justification), students see the fee up front.
 * Uses a dedicated route so no other suite can interfere.
 */
class RouteFeeIntegrationTest extends AbstractIntegrationTest {

    @Autowired private RouteRepository routeRepository;
    @Autowired private RouteStopRepository routeStopRepository;
    @Autowired private SubscriptionPeriodRepository periodRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private PaymentRepository paymentRepository;

    @Test
    void managerPricesListAndLookup() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        Fixture fx = fixture();
        BigDecimal amount = new BigDecimal("1500.00");

        MvcResult created = mockMvc.perform(post("/api/route-fees")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "routeId", fx.routeId().toString(),
                                "periodId", fx.periodId().toString(),
                                "amount", amount,
                                "currency", "EGP"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(1500.00))
                .andExpect(jsonPath("$.data.routeCode").value(fx.routeCode()))
                .andReturn();
        UUID feeId = UUID.fromString(jsonNode(created).path("data").path("id").asText());

        // upsert same (route x period) updates in place
        mockMvc.perform(post("/api/route-fees")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "routeId", fx.routeId().toString(),
                                "periodId", fx.periodId().toString(),
                                "amount", new BigDecimal("1600.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(feeId.toString()))
                .andExpect(jsonPath("$.data.amount").value(1600.00));

        // students can read the price list (application form needs it)
        User outsider = newStudent("fee-reader");
        String readerToken = login(outsider.getEmail(), DEV_PASSWORD);
        mockMvc.perform(get("/api/route-fees")
                        .param("routeId", fx.routeId().toString())
                        .header("Authorization", bearer(readerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].amount").value(1600.00));
        mockMvc.perform(get("/api/route-fees/lookup")
                        .param("routeId", fx.routeId().toString())
                        .param("periodId", fx.periodId().toString())
                        .header("Authorization", bearer(readerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(1600.00));

        // students cannot write prices -> 403
        mockMvc.perform(post("/api/route-fees")
                        .header("Authorization", bearer(readerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "routeId", fx.routeId().toString(),
                                "periodId", fx.periodId().toString(),
                                "amount", new BigDecimal("1.00")))))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvalSnapshotsFeeAndConfirmEnforcesIt() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        String accounting = loginAsDev("accounting@utms.local");
        Fixture fx = fixture();
        setFee(manager, fx, new BigDecimal("1500.00"));

        // exact amount confirms cleanly, expectedAmount visible in the view
        Payment p1 = approvedPayment("fee-exact", fx, manager);
        mockMvc.perform(post("/api/payments/" + p1.getId() + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new BigDecimal("1500.00"),
                                "reference", "REC-FEE-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.expectedAmount").value(1500.00));
        assertEquals(0, subscriptionRepository.findById(p1.getSubscription().getId())
                .orElseThrow().getFeeAmount().compareTo(new BigDecimal("1500.00")));

        // mismatch without justification -> 422
        Payment p2 = approvedPayment("fee-short", fx, manager);
        mockMvc.perform(post("/api/payments/" + p2.getId() + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new BigDecimal("1400.00"),
                                "reference", "REC-FEE-2"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FEE_MISMATCH"));
        assertEquals(PaymentStatus.UNVERIFIED,
                paymentRepository.findById(p2.getId()).orElseThrow().getStatus());

        // mismatch WITH written justification -> accepted with audit trail
        mockMvc.perform(post("/api/payments/" + p2.getId() + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new BigDecimal("1400.00"),
                                "reference", "REC-FEE-2",
                                "notes", "Sibling discount approved by finance"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
    }

    @Test
    void unpricedRoutesKeepLegacyBehavior() throws Exception {
        String manager = loginAsDev("transport@utms.local");
        String accounting = loginAsDev("accounting@utms.local");
        Fixture fx = fixture(); // no fee set for this route

        Payment payment = approvedPayment("fee-legacy", fx, manager);
        UUID subId = payment.getSubscription().getId();
        assertNull(subscriptionRepository.findById(subId).orElseThrow().getFeeAmount());
        mockMvc.perform(post("/api/payments/" + payment.getId() + "/confirm")
                        .header("Authorization", bearer(accounting))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", new BigDecimal("999.99"),
                                "reference", "REC-FEE-9"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
    }

    // ------------------------------------------------------------------ helpers

    private record Fixture(UUID periodId, UUID routeId, UUID stopId, String routeCode) {}

    private Fixture fixture() {
        SubscriptionPeriod period = periodRepository.findByActiveTrueOrderByStartDateDesc()
                .stream().findFirst().orElseThrow();
        String code = "RF" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Route route = new Route();
        route.setRouteCode(code);
        route.setRouteName("Fee test route " + code);
        route.setOrigin("Origin");
        route.setDestination("Campus");
        route.setArrivalTime(LocalTime.of(7, 30));
        route.setDurationMinutes(45);
        route.setDirection(RouteDirection.BIDIRECTIONAL);
        route.setActive(true);
        route = routeRepository.save(route);
        RouteStop stop = new RouteStop();
        stop.setRoute(route);
        stop.setStopName("Fee stop");
        stop.setSequence(1);
        stop.setActive(true);
        stop = routeStopRepository.save(stop);
        return new Fixture(period.getId(), route.getId(), stop.getId(), code);
    }

    private void setFee(String manager, Fixture fx, BigDecimal amount) throws Exception {
        mockMvc.perform(post("/api/route-fees")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "routeId", fx.routeId().toString(),
                                "periodId", fx.periodId().toString(),
                                "amount", amount))))
                .andExpect(status().isCreated());
    }

    private Payment approvedPayment(String namePrefix, Fixture fx, String manager) throws Exception {
        User student = newStudent(namePrefix);
        String studentToken = login(student.getEmail(), DEV_PASSWORD);
        MvcResult app = mockMvc.perform(post("/api/transport/applications")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "periodId", fx.periodId().toString(),
                                "routeId", fx.routeId().toString(),
                                "pickupPointId", fx.stopId().toString()))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID applicationId = UUID.fromString(jsonNode(app).path("data").path("id").asText());
        mockMvc.perform(post("/api/transport/applications/" + applicationId + "/approve")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pickupPointId", fx.stopId().toString()))))
                .andExpect(status().isOk());
        Subscription sub = subscriptionRepository
                .findByUserId(student.getId()).stream().findFirst().orElseThrow();
        return paymentRepository.findBySubscriptionId(sub.getId()).orElseThrow();
    }
}
