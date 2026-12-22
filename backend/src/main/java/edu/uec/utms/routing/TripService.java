package edu.uec.utms.routing;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.boarding.NoShowFlag;
import edu.uec.utms.boarding.NoShowFlagRepository;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import edu.uec.utms.subscription.TripPassenger;
import edu.uec.utms.subscription.TripPassengerRepository;
import jakarta.validation.constraints.NotNull;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Trip lifecycle (spec §7, API.md §11): SCHEDULED → BOARDING → IN_PROGRESS →
 * ARRIVED → COMPLETED, with CANCELLED from any non-terminal state.
 */
@Service
public class TripService {

    private static final Map<TripStatus, Set<TripStatus>> TRANSITIONS = Map.of(
            TripStatus.SCHEDULED, Set.of(TripStatus.BOARDING, TripStatus.CANCELLED),
            TripStatus.BOARDING, Set.of(TripStatus.IN_PROGRESS, TripStatus.CANCELLED),
            TripStatus.IN_PROGRESS, Set.of(TripStatus.ARRIVED, TripStatus.CANCELLED),
            TripStatus.ARRIVED, Set.of(TripStatus.COMPLETED, TripStatus.CANCELLED),
            TripStatus.COMPLETED, Set.of(),
            TripStatus.CANCELLED, Set.of());

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final BusRepository busRepository;
    private final DriverRepository driverRepository;
    private final TripPassengerRepository passengerRepository;
    private final NoShowFlagRepository noShowRepository;
    private final StudentRepository studentRepository;
    private final AuditService auditService;

    public TripService(TripRepository tripRepository,
                       RouteRepository routeRepository,
                       BusRepository busRepository,
                       DriverRepository driverRepository,
                       TripPassengerRepository passengerRepository,
                       NoShowFlagRepository noShowRepository,
                       StudentRepository studentRepository,
                       AuditService auditService) {
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.busRepository = busRepository;
        this.driverRepository = driverRepository;
        this.passengerRepository = passengerRepository;
        this.noShowRepository = noShowRepository;
        this.studentRepository = studentRepository;
        this.auditService = auditService;
    }

    public record ScheduleRequest(
            @NotNull UUID routeId,
            @NotNull UUID busId,
            UUID driverId,
            @NotNull LocalDate tripDate,
            @NotNull RouteDirection direction,
            @NotNull Instant scheduledStart) {}

    public record ReassignRequest(UUID busId, UUID driverId) {}

    public record CancelRequest(String reason, String note) {}

    public record TripResponse(
            UUID id, UUID routeId, String routeCode, String routeName,
            UUID busId, String busNumber, int capacity,
            UUID driverId, String driverName,
            LocalDate tripDate, RouteDirection direction,
            Instant scheduledStart, Instant actualStart, Instant actualEnd,
            TripStatus status, String cancelReason, String cancelNote,
            int passengerCount) {}

    public static TripResponse toResponse(Trip t) {
        return new TripResponse(
                t.getId(), t.getRoute().getId(), t.getRoute().getRouteCode(), t.getRoute().getRouteName(),
                t.getBus().getId(), t.getBus().getBusNumber(), t.getBus().getCapacity(),
                t.getDriver() != null ? t.getDriver().getId() : null,
                t.getDriver() != null ? t.getDriver().getFullName() : null,
                t.getTripDate(), t.getDirection(), t.getScheduledStart(),
                t.getActualStart(), t.getActualEnd(), t.getStatus(),
                t.getCancelReason(), t.getCancelNote(), t.getPassengerCount());
    }

    @Transactional(readOnly = true)
    public Page<TripResponse> list(LocalDate date, TripStatus status, UUID routeId,
                                   UUID driverId, Pageable pageable) {
        Specification<Trip> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (date != null) {
                predicates.add(cb.equal(root.get("tripDate"), date));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (routeId != null) {
                predicates.add(cb.equal(root.get("route").get("id"), routeId));
            }
            if (driverId != null) {
                predicates.add(cb.equal(root.get("driver").get("id"), driverId));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        return tripRepository.findAll(spec, pageable).map(TripService::toResponse);
    }

    @Transactional(readOnly = true)
    public TripResponse get(UUID id) {
        Trip trip = tripRepository.findByIdDetailed(id);
        if (trip == null) {
            throw ApiException.notFound("Trip");
        }
        return toResponse(trip);
    }

    /** Trips assigned to the current driver on a given day (driver dashboard). */
    @Transactional(readOnly = true)
    public List<TripResponse> myTrips(LocalDate date) {
        CurrentUser actor = CurrentUser.require();
        Driver driver = driverRepository.findByUserId(actor.id())
                .orElseThrow(ApiException::forbidden);
        return tripRepository.findDriverDay(driver.getId(), date).stream()
                .map(TripService::toResponse).toList();
    }

    @Transactional
    public TripResponse schedule(ScheduleRequest req) {
        if (req.direction() == RouteDirection.BIDIRECTIONAL) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Trips must be MORNING_TO_UNIVERSITY or RETURN_FROM_UNIVERSITY.");
        }
        Route route = routeRepository.findById(req.routeId())
                .filter(Route::isActive)
                .orElseThrow(() -> ApiException.notFound("Route"));
        Bus bus = busRepository.findById(req.busId())
                .filter(Bus::isActive)
                .orElseThrow(() -> ApiException.notFound("Bus"));
        Driver driver = null;
        if (req.driverId() != null) {
            driver = driverRepository.findById(req.driverId())
                    .filter(Driver::isActive)
                    .orElseThrow(() -> ApiException.notFound("Driver"));
            if (tripRepository.hasDriverConflict(driver.getId(), req.tripDate(), req.direction())) {
                throw new ApiException(ErrorCode.CONFLICT,
                        "Driver is already assigned to another trip on this date and direction.");
            }
        }
        Trip trip = new Trip();
        trip.setRoute(route);
        trip.setBus(bus);
        trip.setDriver(driver);
        trip.setTripDate(req.tripDate());
        trip.setDirection(req.direction());
        trip.setScheduledStart(req.scheduledStart());
        trip.setStatus(TripStatus.SCHEDULED);
        try {
            trip = tripRepository.saveAndFlush(trip);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A trip is already scheduled for this route, date, direction and time.");
        }
        auditService.record(AuditAction.TRIP_CREATE, "Trip", trip.getId(),
                null, Map.of("routeCode", route.getRouteCode(), "tripDate", req.tripDate().toString()));
        return toResponse(tripRepository.findByIdDetailed(trip.getId()));
    }

    @Transactional
    public TripResponse start(UUID id) {
        return transition(id, TripStatus.BOARDING, AuditAction.TRIP_START, false);
    }

    @Transactional
    public TripResponse depart(UUID id) {
        TripResponse res = transition(id, TripStatus.IN_PROGRESS, AuditAction.TRIP_DEPART, true);
        return res;
    }

    @Transactional
    public TripResponse arrive(UUID id) {
        return transition(id, TripStatus.ARRIVED, AuditAction.TRIP_ARRIVE, false);
    }

    @Transactional
    public TripResponse complete(UUID id) {
        Trip trip = loadOperated(id);
        move(trip, TripStatus.COMPLETED);
        trip.setActualEnd(Instant.now());
        auditService.record(AuditAction.TRIP_END, "Trip", trip.getId(),
                Map.of("status", TripStatus.ARRIVED.name()),
                Map.of("status", TripStatus.COMPLETED.name()));
        flagNoShows(trip);
        return toResponse(tripRepository.findByIdDetailed(trip.getId()));
    }

    @Transactional
    public TripResponse cancel(UUID id, CancelRequest req) {
        Trip trip = loadOperated(id);
        move(trip, TripStatus.CANCELLED);
        trip.setCancelReason(req.reason());
        trip.setCancelNote(req.note());
        auditService.record(AuditAction.TRIP_CANCEL, "Trip", trip.getId(),
                null, Map.of("reason", String.valueOf(req.reason())));
        return toResponse(tripRepository.findByIdDetailed(trip.getId()));
    }

    @Transactional
    public TripResponse reassign(UUID id, ReassignRequest req) {
        CurrentUser.require();
        Trip trip = tripRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("Trip"));
        if (trip.getStatus() != TripStatus.SCHEDULED) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only SCHEDULED trips can be reassigned.");
        }
        Map<String, Object> before = Map.of(
                "busId", String.valueOf(trip.getBus().getId()),
                "driverId", String.valueOf(trip.getDriver() != null ? trip.getDriver().getId() : null));
        if (req.busId() != null) {
            Bus bus = busRepository.findById(req.busId())
                    .filter(Bus::isActive)
                    .orElseThrow(() -> ApiException.notFound("Bus"));
            trip.setBus(bus);
        }
        if (req.driverId() != null) {
            Driver driver = driverRepository.findById(req.driverId())
                    .filter(Driver::isActive)
                    .orElseThrow(() -> ApiException.notFound("Driver"));
            if (tripRepository.hasDriverConflict(driver.getId(), trip.getTripDate(), trip.getDirection())) {
                throw new ApiException(ErrorCode.CONFLICT,
                        "Driver is already assigned to another trip on this date and direction.");
            }
            trip.setDriver(driver);
        }
        auditService.record(AuditAction.TRIP_REASSIGN, "Trip", trip.getId(), before,
                Map.of("busId", String.valueOf(trip.getBus().getId()),
                        "driverId", String.valueOf(trip.getDriver() != null ? trip.getDriver().getId() : null)));
        return toResponse(tripRepository.findByIdDetailed(trip.getId()));
    }

    // ------------------------------------------------------------------ internals

    private Trip loadOperated(UUID id) {
        Trip trip = tripRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("Trip"));
        requireOperator(trip, CurrentUser.require());
        return trip;
    }

    private TripResponse transition(UUID id, TripStatus to, AuditAction action, boolean stampStart) {
        Trip trip = loadOperated(id);
        TripStatus from = trip.getStatus();
        move(trip, to);
        if (stampStart) {
            trip.setActualStart(Instant.now());
        }
        auditService.record(action, "Trip", trip.getId(),
                Map.of("status", from.name()), Map.of("status", to.name()));
        return toResponse(tripRepository.findByIdDetailed(trip.getId()));
    }

    private void move(Trip trip, TripStatus to) {
        TripStatus from = trip.getStatus();
        if (from == to) {
            return;
        }
        if (!TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot move trip from " + from + " to " + to + ".");
        }
        trip.setStatus(to);
    }

    /** Drivers with TRIP_OPERATE may only operate their own trips. */
    private void requireOperator(Trip trip, CurrentUser actor) {
        if (actor.has(Permissions.TRIP_MANAGE)) {
            return;
        }
        if (!actor.has(Permissions.TRIP_OPERATE)) {
            throw ApiException.forbidden();
        }
        Driver driver = driverRepository.findByUserId(actor.id())
                .orElseThrow(ApiException::forbidden);
        if (trip.getDriver() == null || !trip.getDriver().getId().equals(driver.getId())) {
            throw ApiException.forbidden();
        }
    }

    /** Allocated-but-never-boarded students become no-show flags on completion. */
    private void flagNoShows(Trip trip) {
        for (TripPassenger tp : passengerRepository.findByTripId(trip.getId())) {
            if (tp.isBoarded() || tp.getPassengerType() != TripPassenger.PassengerType.STUDENT
                    || tp.getStudent() == null) {
                continue;
            }
            Student student = tp.getStudent();
            if (noShowRepository.existsByStudentIdAndTripId(student.getId(), trip.getId())) {
                continue;
            }
            NoShowFlag flag = new NoShowFlag();
            flag.setStudent(student);
            flag.setTrip(trip);
            noShowRepository.save(flag);
            student.setNoShowCount(student.getNoShowCount() + 1);
            student.setConsecutiveNoShows(student.getConsecutiveNoShows() + 1);
            studentRepository.save(student);
            auditService.record(AuditAction.NO_SHOW_FLAG, "NoShowFlag", flag.getId(),
                    null, Map.of("studentId", student.getId().toString(),
                            "tripId", trip.getId().toString()));
        }
    }
}
