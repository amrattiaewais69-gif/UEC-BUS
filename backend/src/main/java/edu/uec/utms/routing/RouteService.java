package edu.uec.utms.routing;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Routes + pickup points (spec §7–§9). */
@Service
public class RouteService {

    private static final String HH_MM = "^([01]\\d|2[0-3]):[0-5]\\d$";

    private final RouteRepository routeRepository;
    private final RouteStopRepository stopRepository;
    private final RouteAssignmentRepository assignmentRepository;
    private final edu.uec.utms.subscription.SubscriptionRepository subscriptionRepository;
    private final edu.uec.utms.subscription.SubscriptionApplicationRepository applicationRepository;
    private final AuditService auditService;

    public RouteService(RouteRepository routeRepository, RouteStopRepository stopRepository,
                        RouteAssignmentRepository assignmentRepository,
                        edu.uec.utms.subscription.SubscriptionRepository subscriptionRepository,
                        edu.uec.utms.subscription.SubscriptionApplicationRepository applicationRepository,
                        AuditService auditService) {
        this.routeRepository = routeRepository;
        this.stopRepository = stopRepository;
        this.assignmentRepository = assignmentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.applicationRepository = applicationRepository;
        this.auditService = auditService;
    }

    // ----------------------------------------------------------------- DTOs
    public record RouteRequest(
            @NotBlank @Size(max = 32) String routeCode,
            @NotBlank @Size(max = 128) String routeName,
            @Size(max = 512) String description,
            @NotBlank String origin,
            @NotBlank String destination,
            @NotBlank @Pattern(regexp = HH_MM, message = "must be HH:mm") String arrivalTime,
            @Min(value = 5, message = "must be at least 5 minutes")
            @Max(value = 600, message = "must be 600 minutes or less") int durationMinutes,
            RouteDirection direction,
            Boolean active) {}

    public record RouteResponse(UUID id, String routeCode, String routeName, String description,
                                String origin, String destination, String arrivalTime,
                                int durationMinutes, RouteDirection direction, boolean active) {}

    public record StopRequest(
            @NotBlank @Size(max = 128) String stopName,
            @Size(max = 255) String address,
            @NotNull BigDecimal latitude,
            @NotNull BigDecimal longitude,
            @Min(value = 1, message = "must be greater than 0") int sequence,
            @Pattern(regexp = HH_MM, message = "must be HH:mm") String expectedPickupTime,
            Boolean active) {}

    public record StopResponse(UUID id, UUID routeId, String stopName, String address,
                               BigDecimal latitude, BigDecimal longitude, int sequence,
                               String expectedPickupTime, boolean active) {}

    // --------------------------------------------------------------- routes
    @Transactional(readOnly = true)
    public Page<RouteResponse> list(String q, Boolean active, Pageable pageable) {
        return routeRepository.search(q == null ? null : q.trim().toLowerCase(Locale.ROOT),
                active, pageable).map(this::toRoute);
    }

    @Transactional(readOnly = true)
    public RouteResponse get(UUID id) {
        return toRoute(routeRepository.findById(id).orElseThrow(() -> ApiException.notFound("Route")));
    }

    @Transactional
    public RouteResponse create(RouteRequest request) {
        if (routeRepository.existsByRouteCodeIgnoreCase(request.routeCode().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Route code already exists.");
        }
        Route route = new Route();
        applyRoute(route, request);
        Route saved = routeRepository.save(route);
        auditService.record(AuditAction.ROUTE_CREATE, "Route", saved.getId(),
                null, MapSnap.of("routeCode", saved.getRouteCode()));
        return toRoute(saved);
    }

    @Transactional
    public RouteResponse update(UUID id, RouteRequest request) {
        Route route = routeRepository.findById(id).orElseThrow(() -> ApiException.notFound("Route"));
        if (!route.getRouteCode().equalsIgnoreCase(request.routeCode().trim())
                && routeRepository.existsByRouteCodeIgnoreCase(request.routeCode().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Route code already exists.");
        }
        applyRoute(route, request);
        Route saved = routeRepository.save(route);
        auditService.record(AuditAction.ROUTE_UPDATE, "Route", id);
        return toRoute(saved);
    }

    /** Delete a route: owned rows (assignments, stops) go first, references block with 409. */
    @Transactional
    public void delete(UUID id) {
        Route route = requireRoute(id);
        if (subscriptionRepository.existsByRouteId(id) || applicationRepository.existsByRouteId(id)) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "This route is referenced by subscriptions or applications and cannot be deleted.");
        }
        List<RouteAssignment> routeAssignments = assignmentRepository.findByRoute(id);
        if (!routeAssignments.isEmpty()) {
            assignmentRepository.deleteAll(routeAssignments);
            assignmentRepository.flush();
        }
        List<RouteStop> stops = stopRepository.findByRouteIdOrderBySequenceAsc(id);
        if (!stops.isEmpty()) {
            stopRepository.deleteAll(stops);
            stopRepository.flush();
        }
        routeRepository.delete(route);
        try {
            routeRepository.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "This route is still referenced by trips or boarding data and cannot be deleted.",
                    e);
        }
        auditService.record(AuditAction.ROUTE_DELETE, "Route", id, route.getRouteCode(), null);
    }

    private void applyRoute(Route route, RouteRequest request) {
        route.setRouteCode(request.routeCode().trim().toUpperCase(Locale.ROOT));
        route.setRouteName(request.routeName().trim());
        route.setDescription(request.description());
        route.setOrigin(request.origin().trim());
        route.setDestination(request.destination().trim());
        route.setArrivalTime(LocalTime.parse(request.arrivalTime()));
        route.setDurationMinutes(request.durationMinutes());
        route.setDirection(request.direction() == null ? RouteDirection.BIDIRECTIONAL : request.direction());
        if (request.active() != null) {
            route.setActive(request.active());
        }
    }

    // ---------------------------------------------------------------- stops
    @Transactional(readOnly = true)
    public List<StopResponse> listStops(UUID routeId, boolean activeOnly) {
        requireRoute(routeId);
        List<RouteStop> stops = activeOnly
                ? stopRepository.findActiveByRoute(routeId)
                : stopRepository.findByRouteIdOrderBySequenceAsc(routeId);
        return stops.stream().map(this::toStop).toList();
    }

    @Transactional
    public StopResponse createStop(UUID routeId, StopRequest request) {
        Route route = requireRoute(routeId);
        if (stopRepository.existsByRouteIdAndSequence(routeId, request.sequence())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A pickup point with this sequence already exists on the route.");
        }
        RouteStop stop = new RouteStop();
        stop.setRoute(route);
        applyStop(stop, request);
        RouteStop saved = stopRepository.save(stop);
        auditService.record(AuditAction.ROUTE_STOP_CREATE, "RouteStop", saved.getId(),
                null, MapSnap.of("stopName", saved.getStopName(), "sequence", saved.getSequence()));
        return toStop(saved);
    }

    @Transactional
    public StopResponse updateStop(UUID routeId, UUID stopId, StopRequest request) {
        requireRoute(routeId);
        RouteStop stop = stopRepository.findByIdAndRouteId(stopId, routeId)
                .orElseThrow(() -> ApiException.notFound("Pickup point"));
        if (stop.getSequence() != request.sequence()
                && stopRepository.existsByRouteIdAndSequenceAndIdNot(routeId, request.sequence(), stopId)) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A pickup point with this sequence already exists on the route.");
        }
        applyStop(stop, request);
        RouteStop saved = stopRepository.save(stop);
        auditService.record(AuditAction.ROUTE_STOP_UPDATE, "RouteStop", stopId);
        return toStop(saved);
    }

    private void applyStop(RouteStop stop, StopRequest request) {
        stop.setStopName(request.stopName().trim());
        stop.setAddress(request.address());
        stop.setLatitude(request.latitude());
        stop.setLongitude(request.longitude());
        stop.setSequence(request.sequence());
        stop.setExpectedPickupTime(request.expectedPickupTime() == null || request.expectedPickupTime().isBlank()
                ? null : LocalTime.parse(request.expectedPickupTime()));
        if (request.active() != null) {
            stop.setActive(request.active());
        }
    }

    // -------------------------------------------------------------- helpers
    Route requireRoute(UUID routeId) {
        return routeRepository.findById(routeId).orElseThrow(() -> ApiException.notFound("Route"));
    }

    @Transactional(readOnly = true)
    public void assertStopBelongsToRoute(UUID routeId, UUID stopId) {
        if (stopId != null && stopRepository.findByIdAndRouteId(stopId, routeId).isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Pickup point does not belong to the selected route.");
        }
    }

    private RouteResponse toRoute(Route r) {
        return new RouteResponse(r.getId(), r.getRouteCode(), r.getRouteName(), r.getDescription(),
                r.getOrigin(), r.getDestination(), r.getArrivalTime().toString(),
                r.getDurationMinutes(), r.getDirection(), r.isActive());
    }

    private StopResponse toStop(RouteStop s) {
        return new StopResponse(s.getId(), s.getRoute().getId(), s.getStopName(), s.getAddress(),
                s.getLatitude(), s.getLongitude(), s.getSequence(),
                s.getExpectedPickupTime() == null ? null : s.getExpectedPickupTime().toString(),
                s.isActive());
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
