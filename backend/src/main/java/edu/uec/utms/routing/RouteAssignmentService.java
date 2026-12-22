package edu.uec.utms.routing;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.subscription.SubscriptionPeriod;
import edu.uec.utms.subscription.SubscriptionPeriodRepository;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Route ↔ bus (+driver) roster (ARCHITECTURE §6.4). Phase 1 managers maintain it
 * manually; capacity reporting sums the active rows.
 */
@Service
public class RouteAssignmentService {

    private final RouteAssignmentRepository assignments;
    private final RouteRepository routes;
    private final BusRepository buses;
    private final DriverRepository drivers;
    private final SubscriptionPeriodRepository periods;
    private final AuditService auditService;

    public RouteAssignmentService(RouteAssignmentRepository assignments, RouteRepository routes,
                                  BusRepository buses, DriverRepository drivers,
                                  SubscriptionPeriodRepository periods, AuditService auditService) {
        this.assignments = assignments;
        this.routes = routes;
        this.buses = buses;
        this.drivers = drivers;
        this.periods = periods;
        this.auditService = auditService;
    }

    public record AssignmentRequest(@NotNull UUID busId, UUID driverId, UUID periodId) {}

    public record AssignmentResponse(UUID id, UUID routeId, String routeCode, UUID busId,
                                     String busNumber, int capacity, UUID driverId,
                                     String driverName, UUID periodId, String periodName,
                                     boolean active) {}

    @Transactional(readOnly = true)
    public List<AssignmentResponse> list(UUID routeId) {
        requireRoute(routeId);
        return assignments.findByRoute(routeId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public AssignmentResponse create(UUID routeId, AssignmentRequest request) {
        Route route = requireRoute(routeId);
        Bus bus = buses.findById(request.busId()).orElseThrow(() -> ApiException.notFound("Bus"));
        if (!bus.isActive()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot assign an inactive bus to a route.");
        }
        Driver driver = null;
        if (request.driverId() != null) {
            driver = drivers.findById(request.driverId())
                    .orElseThrow(() -> ApiException.notFound("Driver"));
        }
        SubscriptionPeriod period = null;
        if (request.periodId() != null) {
            period = periods.findById(request.periodId())
                    .orElseThrow(() -> ApiException.notFound("Subscription period"));
            if (assignments.existsByRouteIdAndBusIdAndSubscriptionPeriodId(routeId, bus.getId(),
                    period.getId())) {
                throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                        "This bus is already assigned to the route for that period.");
            }
        }

        RouteAssignment assignment = new RouteAssignment();
        assignment.setRoute(route);
        assignment.setBus(bus);
        assignment.setDriver(driver);
        assignment.setSubscriptionPeriod(period);
        RouteAssignment saved = assignments.save(assignment);
        auditService.record(AuditAction.ROUTE_ASSIGNMENT_CREATE, "RouteAssignment", saved.getId(),
                null, MapSnap.of("routeId", routeId, "busId", bus.getId(),
                        "busNumber", bus.getBusNumber(), "driverId",
                        driver == null ? null : driver.getId()));
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID routeId, UUID assignmentId) {
        requireRoute(routeId);
        RouteAssignment assignment = assignments.findByIdDetailed(assignmentId)
                .filter(a -> a.getRoute().getId().equals(routeId))
                .orElseThrow(() -> ApiException.notFound("Route assignment"));
        assignments.delete(assignment);
        auditService.record(AuditAction.ROUTE_ASSIGNMENT_DELETE, "RouteAssignment", assignmentId,
                MapSnap.of("routeId", routeId, "busId", assignment.getBus().getId()), null);
    }

    private Route requireRoute(UUID routeId) {
        return routes.findById(routeId).orElseThrow(() -> ApiException.notFound("Route"));
    }

    private AssignmentResponse toResponse(RouteAssignment a) {
        return new AssignmentResponse(
                a.getId(),
                a.getRoute().getId(),
                a.getRoute().getRouteCode(),
                a.getBus().getId(),
                a.getBus().getBusNumber(),
                a.getBus().getCapacity(),
                a.getDriver() == null ? null : a.getDriver().getId(),
                a.getDriver() == null ? null : a.getDriver().getFullName(),
                a.getSubscriptionPeriod() == null ? null : a.getSubscriptionPeriod().getId(),
                a.getSubscriptionPeriod() == null ? null : a.getSubscriptionPeriod().getName(),
                a.isActive());
    }

    static final class MapSnap {
        private MapSnap() {}

        static java.util.Map<String, Object> of(Object... kv) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (kv[i + 1] != null) {
                    map.put(String.valueOf(kv[i]), kv[i + 1]);
                }
            }
            return map;
        }
    }
}
