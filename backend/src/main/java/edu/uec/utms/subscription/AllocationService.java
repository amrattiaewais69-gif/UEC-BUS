package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteAssignment;
import edu.uec.utms.routing.RouteAssignmentRepository;
import edu.uec.utms.routing.RouteRepository;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seat allocation engine (spec §15): assigns buses to ACTIVE subscriptions,
 * moves overflow to a FIFO waiting list, and promotes the waiting list when
 * seats free up (replay). Capacity comes from active route assignments.
 */
@Service
public class AllocationService {

    private final SubscriptionRepository subscriptionRepository;
    private final WaitingListEntryRepository waitingListRepository;
    private final RouteRepository routeRepository;
    private final SubscriptionPeriodRepository periodRepository;
    private final RouteAssignmentRepository assignmentRepository;
    private final AuditService auditService;

    public AllocationService(SubscriptionRepository subscriptionRepository,
                             WaitingListEntryRepository waitingListRepository,
                             RouteRepository routeRepository,
                             SubscriptionPeriodRepository periodRepository,
                             RouteAssignmentRepository assignmentRepository,
                             AuditService auditService) {
        this.subscriptionRepository = subscriptionRepository;
        this.waitingListRepository = waitingListRepository;
        this.routeRepository = routeRepository;
        this.periodRepository = periodRepository;
        this.assignmentRepository = assignmentRepository;
        this.auditService = auditService;
    }

    public record RunRequest(@NotNull UUID routeId, @NotNull UUID periodId) {}

    public record AllocationResult(
            UUID routeId, UUID periodId, int capacity, int activeCount,
            int busAssigned, List<UUID> movedToWaiting) {}

    public record ReplayResult(
            UUID routeId, UUID periodId, int capacity, int activeCount,
            List<UUID> promotedSubscriptionIds) {}

    @Transactional
    public AllocationResult allocate(UUID routeId, UUID periodId) {
        CapacityPlan plan = loadPlan(routeId, periodId);
        List<Subscription> actives = subscriptionRepository.findActiveByRouteAndPeriod(routeId, periodId);

        Map<UUID, Integer> load = new HashMap<>();
        for (Subscription s : actives) {
            if (s.getBus() != null) {
                load.merge(s.getBus().getId(), 1, Integer::sum);
            }
        }
        int busAssigned = 0;
        for (Subscription s : actives) {
            if (s.getBus() != null) {
                continue;
            }
            Bus seat = firstBusWithSeat(plan, load);
            if (seat == null) {
                break;
            }
            s.setBus(seat);
            load.merge(seat.getId(), 1, Integer::sum);
            subscriptionRepository.save(s);
            busAssigned++;
            auditService.record(AuditAction.SUBSCRIPTION_ASSIGN, "Subscription", s.getId(),
                    null, Map.of("busId", seat.getId().toString()));
        }

        List<UUID> movedToWaiting = new ArrayList<>();
        if (actives.size() > plan.capacity()) {
            for (Subscription extra : actives.subList(plan.capacity(), actives.size())) {
                extra.setStatus(SubscriptionStatus.WAITING_LIST);
                subscriptionRepository.save(extra);
                WaitingListEntry entry = new WaitingListEntry();
                entry.setStudent(extra.getStudent());
                entry.setSubscription(extra);
                entry.setRoute(plan.route());
                entry.setPickupPoint(extra.getPickupPoint());
                entry.setSubscriptionPeriod(plan.period());
                entry.setRequestedAt(Instant.now());
                entry.setPriority(0);
                entry.setPosition(waitingListRepository.nextPosition(routeId, periodId));
                entry.setStatus(WaitingListStatus.WAITING);
                waitingListRepository.save(entry);
                movedToWaiting.add(extra.getId());
                auditService.record(AuditAction.WAITING_LIST_ALLOCATE, "WaitingListEntry", entry.getId(),
                        null, Map.of("subscriptionId", extra.getId().toString()));
            }
        }
        int activeCount = subscriptionRepository
                .findActiveByRouteAndPeriod(routeId, periodId).size();
        return new AllocationResult(routeId, periodId, plan.capacity(), activeCount,
                busAssigned, movedToWaiting);
    }

    @Transactional
    public ReplayResult replay(UUID routeId, UUID periodId) {
        CapacityPlan plan = loadPlan(routeId, periodId);
        int activeCount = subscriptionRepository
                .findActiveByRouteAndPeriod(routeId, periodId).size();
        int free = plan.capacity() - activeCount;
        List<UUID> promoted = new ArrayList<>();
        if (free > 0) {
            for (WaitingListEntry entry : waitingListRepository
                    .findOrdered(routeId, WaitingListStatus.WAITING)) {
                if (promoted.size() >= free) {
                    break;
                }
                if (!entry.getSubscriptionPeriod().getId().equals(periodId)) {
                    continue;
                }
                Subscription sub = entry.getSubscription() != null
                        ? subscriptionRepository.findById(entry.getSubscription().getId()).orElse(null)
                        : subscriptionRepository.findLive(
                                entry.getStudent().getId(), periodId).orElse(null);
                if (sub == null || sub.getStatus() != SubscriptionStatus.WAITING_LIST) {
                    continue;
                }
                sub.setStatus(SubscriptionStatus.ACTIVE);
                subscriptionRepository.save(sub);
                entry.setStatus(WaitingListStatus.ALLOCATED);
                entry.setResolvedAt(Instant.now());
                waitingListRepository.save(entry);
                promoted.add(sub.getId());
                auditService.record(AuditAction.WAITING_LIST_ALLOCATE, "WaitingListEntry", entry.getId(),
                        Map.of("status", WaitingListStatus.WAITING.name()),
                        Map.of("status", WaitingListStatus.ALLOCATED.name(),
                                "subscriptionId", sub.getId().toString()));
            }
        }
        int after = subscriptionRepository.findActiveByRouteAndPeriod(routeId, periodId).size();
        return new ReplayResult(routeId, periodId, plan.capacity(), after, promoted);
    }

    // ------------------------------------------------------------------ internals

    private record CapacityPlan(Route route, SubscriptionPeriod period,
                                List<RouteAssignment> assignments, int capacity) {}

    private CapacityPlan loadPlan(UUID routeId, UUID periodId) {
        Route route = routeRepository.findById(routeId)
                .filter(Route::isActive)
                .orElseThrow(() -> ApiException.notFound("Route"));
        SubscriptionPeriod period = periodRepository.findById(periodId)
                .filter(SubscriptionPeriod::isActive)
                .orElseThrow(() -> ApiException.notFound("Period"));
        List<RouteAssignment> assignments = assignmentRepository.findByRoute(routeId).stream()
                .filter(a -> a.isActive() && a.getBus() != null && a.getBus().isActive())
                .toList();
        if (assignments.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Route has no active bus assignments to allocate from.");
        }
        int capacity = assignments.stream().mapToInt(a -> a.getBus().getCapacity()).sum();
        return new CapacityPlan(route, period, assignments, capacity);
    }

    private Bus firstBusWithSeat(CapacityPlan plan, Map<UUID, Integer> load) {
        for (RouteAssignment a : plan.assignments()) {
            if (load.getOrDefault(a.getBus().getId(), 0) < a.getBus().getCapacity()) {
                return a.getBus();
            }
        }
        return null;
    }
}
