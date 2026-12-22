package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Student;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.routing.RouteService;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Phase 1 subscription lifecycle: read/assign bus + pickup point, explicit
 * status transitions and cancellation. Automatic seat allocation and FIFO
 * waiting-list promotion are Phase 2 (ROADMAP.md) — seat occupancy here is a
 * capacity *check*, never an engine.
 */
@Service
public class SubscriptionService {

    /**
     * Allowed status transitions (API.md §7 state machine). Same-status is a no-op;
     * anything else is 409 INVALID_STATE_TRANSITION.
     */
    private static final Map<SubscriptionStatus, Set<SubscriptionStatus>> TRANSITIONS = Map.of(
            SubscriptionStatus.PENDING_PAYMENT,
            Set.of(SubscriptionStatus.PAYMENT_PENDING_VERIFICATION, SubscriptionStatus.PAID,
                    SubscriptionStatus.CANCELLED, SubscriptionStatus.SUSPENDED,
                    SubscriptionStatus.WAITING_LIST),
            SubscriptionStatus.PAYMENT_PENDING_VERIFICATION,
            Set.of(SubscriptionStatus.PAID, SubscriptionStatus.CANCELLED,
                    SubscriptionStatus.SUSPENDED, SubscriptionStatus.WAITING_LIST),
            SubscriptionStatus.PAID,
            Set.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELLED,
                    SubscriptionStatus.SUSPENDED, SubscriptionStatus.WAITING_LIST),
            SubscriptionStatus.ACTIVE,
            Set.of(SubscriptionStatus.EXPIRED, SubscriptionStatus.SUSPENDED,
                    SubscriptionStatus.CANCELLED),
            SubscriptionStatus.SUSPENDED,
            Set.of(SubscriptionStatus.PAID, SubscriptionStatus.ACTIVE,
                    SubscriptionStatus.CANCELLED),
            SubscriptionStatus.WAITING_LIST,
            Set.of(SubscriptionStatus.PAID, SubscriptionStatus.ACTIVE,
                    SubscriptionStatus.CANCELLED),
            SubscriptionStatus.EXPIRED,
            Set.of(SubscriptionStatus.CANCELLED),
            SubscriptionStatus.CANCELLED,
            Set.of()
    );

    private final SubscriptionRepository subscriptions;
    private final BusRepository buses;
    private final RouteStopRepository stops;
    private final RouteService routeService;
    private final AuditService auditService;

    public SubscriptionService(SubscriptionRepository subscriptions, BusRepository buses,
                               RouteStopRepository stops, RouteService routeService,
                               AuditService auditService) {
        this.subscriptions = subscriptions;
        this.buses = buses;
        this.stops = stops;
        this.routeService = routeService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------ read
    @Transactional(readOnly = true)
    public Page<SubscriptionDtos.SubscriptionView> page(SubscriptionStatus status, UUID routeId,
                                                        UUID periodId, String q,
                                                        Pageable pageable) {
        String needle = normalize(q);
        return subscriptions.search(status, routeId, periodId, needle, pageable).map(this::toView);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionDtos.SubscriptionView> mine(UUID userId) {
        return subscriptions.findByUserId(userId).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionDtos.SubscriptionView get(UUID id, CurrentUser actor) {
        Subscription subscription = require(id);
        assertOwnerOrManager(subscription, actor);
        return toView(subscription);
    }

    // --------------------------------------------------------------- manage
    @Transactional
    public SubscriptionDtos.SubscriptionView assign(UUID id,
                                                    SubscriptionDtos.AssignRequest request,
                                                    CurrentUser actor) {
        Subscription subscription = require(id);
        Bus bus = buses.findById(request.busId()).orElseThrow(() -> ApiException.notFound("Bus"));
        if (!bus.isActive()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The selected bus is inactive.");
        }
        routeService.assertStopBelongsToRoute(subscription.getRoute().getId(),
                request.pickupPointId());
        RouteStop stop = stops.findById(request.pickupPointId())
                .orElseThrow(() -> ApiException.notFound("Pickup point"));

        SubscriptionDtos.SubscriptionView before = toView(subscription);
        subscription.setBus(bus);
        subscription.setPickupPoint(stop);
        Subscription saved = subscriptions.save(subscription);
        auditService.record(AuditAction.SUBSCRIPTION_ASSIGN, "Subscription", id, before,
                MapSnap.of("busId", bus.getId(), "busNumber", bus.getBusNumber(),
                        "pickupPointId", stop.getId(), "pickupPointName", stop.getStopName(),
                        "reason", null));
        return toView(saved);
    }

    @Transactional
    public SubscriptionDtos.SubscriptionView changeStatus(UUID id,
                                                          SubscriptionDtos.StatusChangeRequest request,
                                                          CurrentUser actor) {
        Subscription subscription = require(id);
        SubscriptionStatus from = subscription.getStatus();
        SubscriptionStatus to = request.status();

        if (from == to) {
            return toView(subscription); // no-op, still a legal transition
        }
        if (!TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot move a subscription from " + from + " to " + to + ".");
        }
        if (to == SubscriptionStatus.ACTIVE
                && (subscription.getBus() == null || subscription.getPickupPoint() == null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Assign a bus and a pickup point before activating the subscription.");
        }

        SubscriptionDtos.SubscriptionView before = toView(subscription);
        subscription.setStatus(to);
        if (to == SubscriptionStatus.ACTIVE && subscription.getActivatedAt() == null) {
            subscription.setActivatedAt(Instant.now());
        }
        if (to == SubscriptionStatus.CANCELLED) {
            subscription.setCancelledAt(Instant.now());
        }
        Subscription saved = subscriptions.save(subscription);
        auditService.record(AuditAction.SUBSCRIPTION_STATUS_CHANGE, "Subscription", id, before,
                MapSnap.of("status", to.name(), "previousStatus", from.name(),
                        "reason", request.reason()));
        return toView(saved);
    }

    /** Owner or SUBSCRIPTION_MANAGE may cancel; cancellation is terminal. */
    @Transactional
    public SubscriptionDtos.SubscriptionView cancel(UUID id, SubscriptionDtos.CancelRequest request,
                                                    CurrentUser actor) {
        Subscription subscription = require(id);
        boolean manager = actor.has(Permissions.SUBSCRIPTION_MANAGE);
        assertOwnerOrManager(subscription, actor);
        if (!manager && subscription.getStatus() == SubscriptionStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "An active subscription can only be cancelled by the transport office.");
        }
        if (subscription.getStatus() == SubscriptionStatus.CANCELLED) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The subscription is already cancelled.");
        }
        SubscriptionDtos.SubscriptionView before = toView(subscription);
        subscription.setStatus(SubscriptionStatus.CANCELLED);
        subscription.setCancelledAt(Instant.now());
        Subscription saved = subscriptions.save(subscription);
        auditService.record(AuditAction.SUBSCRIPTION_CANCEL, "Subscription", id, before,
                MapSnap.of("reason", request.reason()));
        return toView(saved);
    }

    // -------------------------------------------------------------- helpers
    private Subscription require(UUID id) {
        return subscriptions.findByIdDetailed(id)
                .orElseThrow(() -> ApiException.notFound("Subscription"));
    }

    private void assertOwnerOrManager(Subscription subscription, CurrentUser actor) {
        if (actor.has(Permissions.SUBSCRIPTION_MANAGE)) {
            return;
        }
        UUID ownerUserId = subscription.getStudent().getUserId();
        if (ownerUserId != null && ownerUserId.equals(actor.id())) {
            return;
        }
        throw new ApiException(ErrorCode.FORBIDDEN, "You are not the owner of this subscription.");
    }

    private static String normalize(String q) {
        return (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
    }

    private SubscriptionDtos.SubscriptionView toView(Subscription s) {
        Student student = s.getStudent();
        return new SubscriptionDtos.SubscriptionView(
                s.getId(),
                student.getId(),
                student.getStudentNumber(),
                student.getFullName(),
                student.getFaculty() == null ? null : student.getFaculty().getName(),
                student.getMobile(),
                s.getSubscriptionPeriod().getId(),
                s.getSubscriptionPeriod().getName(),
                s.getRoute().getId(),
                s.getRoute().getRouteCode(),
                s.getRoute().getRouteName(),
                s.getPickupPoint() == null ? null : s.getPickupPoint().getId(),
                s.getPickupPoint() == null ? null : s.getPickupPoint().getStopName(),
                s.getBus() == null ? null : s.getBus().getId(),
                s.getBus() == null ? null : s.getBus().getBusNumber(),
                s.getBus() == null ? null : s.getBus().getCapacity(),
                s.getStatus(),
                s.getStartDate(),
                s.getEndDate(),
                s.getAppliedAt(),
                s.getApprovedAt(),
                s.getActivatedAt());
    }

    static final class MapSnap {
        private MapSnap() {}

        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                map.put(String.valueOf(kv[i]), kv[i + 1]);
            }
            return map;
        }
    }
}
