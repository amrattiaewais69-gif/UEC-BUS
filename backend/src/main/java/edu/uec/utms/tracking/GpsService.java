package edu.uec.utms.tracking;

import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Driver;
import edu.uec.utms.directory.DriverRepository;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.fleet.Bus;
import edu.uec.utms.fleet.BusRepository;
import edu.uec.utms.platform.SettingService;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteAssignmentRepository;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.RouteStopRepository;
import edu.uec.utms.routing.Trip;
import edu.uec.utms.routing.TripRepository;
import edu.uec.utms.routing.TripStatus;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import edu.uec.utms.subscription.Subscription;
import edu.uec.utms.subscription.SubscriptionRepository;
import edu.uec.utms.subscription.SubscriptionStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * GPS ingestion + live readings (spec §7 GPS, API.md §11). Ingestion is
 * restricted to the assigned driver (or managers) and to open trips; readings
 * are scoped so students only see their own route's bus.
 */
@Service
public class GpsService {

    public record LocationRequest(
            @NotNull UUID tripId,
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
            @DecimalMin("0.0") BigDecimal speedKph,
            Short heading) {}

    public record LocationResponse(UUID busId, UUID tripId, Instant recordedAt) {}

    public record LiveBus(
            UUID busId, String busNumber, String routeCode, String routeName,
            String driverName, UUID tripId, TripStatus tripStatus,
            BigDecimal latitude, BigDecimal longitude, BigDecimal speedKph,
            Short heading, Instant recordedAt, boolean stale) {}

    public record BusPosition(
            UUID busId, String busNumber, UUID tripId, TripStatus tripStatus,
            BigDecimal latitude, BigDecimal longitude, BigDecimal speedKph,
            Short heading, Instant recordedAt, boolean stale) {}

    public record TrailPoint(BigDecimal latitude, BigDecimal longitude,
                             BigDecimal speedKph, Instant recordedAt) {}

    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final BusLocationRepository locationRepository;
    private final TripGpsPointRepository pointRepository;
    private final DriverRepository driverRepository;
    private final StudentRepository studentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository stopRepository;
    private final RouteAssignmentRepository assignments;
    private final EtaService etaService;
    private final SettingService settings;

    public GpsService(TripRepository tripRepository,
                      BusRepository busRepository,
                      BusLocationRepository locationRepository,
                      TripGpsPointRepository pointRepository,
                      DriverRepository driverRepository,
                      StudentRepository studentRepository,
                      SubscriptionRepository subscriptionRepository,
                      RouteRepository routeRepository,
                      RouteStopRepository stopRepository,
                      RouteAssignmentRepository assignmentRepository,
                      EtaService etaService,
                      SettingService settings) {
        this.tripRepository = tripRepository;
        this.busRepository = busRepository;
        this.locationRepository = locationRepository;
        this.pointRepository = pointRepository;
        this.driverRepository = driverRepository;
        this.studentRepository = studentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.routeRepository = routeRepository;
        this.stopRepository = stopRepository;
        this.assignments = assignmentRepository;
        this.etaService = etaService;
        this.settings = settings;
    }

    @Transactional
    public LocationResponse ingest(LocationRequest req) {
        CurrentUser actor = CurrentUser.require();
        Trip trip = tripRepository.findByIdDetailed(req.tripId());
        if (trip == null) {
            throw ApiException.notFound("Trip");
        }
        requireTripDriver(trip, actor);
        if (trip.getStatus() != TripStatus.BOARDING && trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new ApiException(ErrorCode.TRIP_NOT_ACTIVE,
                    "Location is only accepted for boarding or in-progress trips.");
        }
        if (req.heading() != null && (req.heading() < 0 || req.heading() > 359)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Heading must be 0-359.");
        }
        Bus bus = trip.getBus();
        Instant now = Instant.now();
        BusLocation location = locationRepository.findById(bus.getId()).orElseGet(() -> {
            BusLocation created = new BusLocation();
            created.setBusId(bus.getId());
            return created;
        });
        location.setTrip(trip);
        location.setLatitude(req.latitude());
        location.setLongitude(req.longitude());
        location.setSpeedKph(req.speedKph());
        location.setHeading(req.heading());
        location.setRecordedAt(now);
        location.setRecordedBy(actor.id());
        locationRepository.save(location);

        TripGpsPoint point = new TripGpsPoint();
        point.setTrip(trip);
        point.setBus(bus);
        point.setLatitude(req.latitude());
        point.setLongitude(req.longitude());
        point.setSpeedKph(req.speedKph());
        point.setRecordedAt(now);
        pointRepository.save(point);
        // No per-ping audit row: at one ping per seconds per bus the audit log
        // would drown; the GPS trail itself is the record.
        return new LocationResponse(bus.getId(), trip.getId(), now);
    }

    @Transactional(readOnly = true)
    public List<LiveBus> live() {
        long staleAfter = settings.getLong("gps.live_stale_seconds", 120L);
        List<LiveBus> out = new ArrayList<>();
        for (BusLocation loc : locationRepository.findAllDetailed()) {
            Trip trip = loc.getTrip();
            out.add(new LiveBus(
                    loc.getBusId(), loc.getBus().getBusNumber(),
                    trip != null ? trip.getRoute().getRouteCode() : null,
                    trip != null ? trip.getRoute().getRouteName() : null,
                    trip != null && trip.getDriver() != null
                            ? trip.getDriver().getFullName() : null,
                    trip != null ? trip.getId() : null,
                    trip != null ? trip.getStatus() : null,
                    loc.getLatitude(), loc.getLongitude(), loc.getSpeedKph(),
                    loc.getHeading(), loc.getRecordedAt(),
                    isStale(loc.getRecordedAt(), staleAfter)));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public BusPosition busPosition(UUID busId) {
        CurrentUser actor = CurrentUser.require();
        Bus bus = busRepository.findById(busId).orElseThrow(() -> ApiException.notFound("Bus"));
        if (!actor.has(Permissions.TRIP_MANAGE) && !actor.has(Permissions.TRIP_MONITOR)) {
            assertStudentRidesBus(actor, bus);
        }
        BusLocation loc = locationRepository.findById(busId).orElse(null);
        if (loc == null) {
            throw ApiException.notFound("Live position");
        }
        Trip trip = loc.getTrip();
        return new BusPosition(busId, bus.getBusNumber(),
                trip != null ? trip.getId() : null,
                trip != null ? trip.getStatus() : null,
                loc.getLatitude(), loc.getLongitude(), loc.getSpeedKph(),
                loc.getHeading(), loc.getRecordedAt(),
                isStale(loc.getRecordedAt(), settings.getLong("gps.live_stale_seconds", 120L)));
    }

    @Transactional(readOnly = true)
    public List<TrailPoint> trail(UUID tripId, int limit) {
        CurrentUser actor = CurrentUser.require();
        Trip trip = tripRepository.findByIdDetailed(tripId);
        if (trip == null) {
            throw ApiException.notFound("Trip");
        }
        if (!actor.has(Permissions.TRIP_MONITOR) && !actor.has(Permissions.TRIP_MANAGE)
                && !isTripDriver(actor, trip)) {
            throw ApiException.forbidden();
        }
        int capped = Math.min(1000, Math.max(1, limit));
        List<TripGpsPoint> points = pointRepository.findLatestByTripId(tripId, capped);
        Collections.reverse(points);
        return points.stream()
                .map(p -> new TrailPoint(p.getLatitude(), p.getLongitude(),
                        p.getSpeedKph(), p.getRecordedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public EtaService.EtaResult eta(UUID routeId, UUID tripId) {
        CurrentUser actor = CurrentUser.require();
        Route route = routeRepository.findById(routeId)
                .filter(Route::isActive)
                .orElseThrow(() -> ApiException.notFound("Route"));
        assertEtaVisible(actor, route);
        Trip trip = tripId != null ? tripRepository.findByIdDetailed(tripId) : pickTrip(route);
        if (trip == null || !trip.getRoute().getId().equals(routeId)) {
            throw ApiException.notFound("Trip");
        }
        List<RouteStop> stops = stopRepository.findByRouteIdOrderBySequenceAsc(routeId);
        List<TripGpsPoint> latest = pointRepository.findLatestByTripId(trip.getId(), 10);
        TripGpsPoint fix = latest.isEmpty() ? null : latest.get(0);
        List<TripGpsPoint> chronological = new ArrayList<>(latest);
        Collections.reverse(chronological);
        Double measured = EtaService.measuredSpeedKmh(chronological);
        double fallback = settings.getLong("gps.average_speed_kmh", 30L);
        long staleAfter = settings.getLong("gps.live_stale_seconds", 120L);
        return etaService.estimate(trip, stops,
                fix != null ? fix.getLatitude().doubleValue() : null,
                fix != null ? fix.getLongitude().doubleValue() : null,
                fix != null ? fix.getRecordedAt() : null,
                measured, fallback, staleAfter);
    }

    // ------------------------------------------------------------------ internals

    private void requireTripDriver(Trip trip, CurrentUser actor) {
        if (actor.has(Permissions.TRIP_MANAGE)) {
            return;
        }
        if (!isTripDriver(actor, trip)) {
            throw ApiException.forbidden();
        }
    }

    private boolean isTripDriver(CurrentUser actor, Trip trip) {
        if (!actor.has(Permissions.TRIP_OPERATE)) {
            return false;
        }
        Driver driver = driverRepository.findByUserId(actor.id()).orElse(null);
        return driver != null && trip.getDriver() != null
                && trip.getDriver().getId().equals(driver.getId());
    }

    private void assertStudentRidesBus(CurrentUser actor, Bus bus) {
        Student student = studentRepository.findByUserId(actor.id())
                .orElseThrow(ApiException::forbidden);
        boolean rides = subscriptionRepository.findByUserId(actor.id()).stream()
                .filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE)
                .anyMatch(s -> isBusOnRoute(s, bus));
        if (!rides) {
            throw ApiException.forbidden();
        }
    }

    private boolean isBusOnRoute(Subscription s, Bus bus) {
        if (s.getBus() != null && s.getBus().getId().equals(bus.getId())) {
            return true;
        }
        return assignments.findByRoute(s.getRoute().getId()).stream()
                .filter(a -> a.isActive() && a.getBus() != null && a.getBus().isActive())
                .anyMatch(a -> a.getBus().getId().equals(bus.getId()));
    }

    private void assertEtaVisible(CurrentUser actor, Route route) {
        if (actor.has(Permissions.TRIP_MANAGE) || actor.has(Permissions.TRIP_MONITOR)) {
            return;
        }
        Driver driver = driverRepository.findByUserId(actor.id()).orElse(null);
        if (driver != null) {
            boolean drives = tripRepository
                    .findByRouteIdAndTripDateAndStatusIn(route.getId(), LocalDate.now(),
                            List.of(TripStatus.BOARDING, TripStatus.IN_PROGRESS))
                    .stream()
                    .anyMatch(t -> t.getDriver() != null
                            && t.getDriver().getId().equals(driver.getId()));
            if (drives) {
                return;
            }
        }
        boolean subscribed = subscriptionRepository.findByUserId(actor.id()).stream()
                .anyMatch(s -> s.getStatus() == SubscriptionStatus.ACTIVE
                        && s.getRoute().getId().equals(route.getId()));
        if (!subscribed) {
            throw ApiException.forbidden();
        }
    }

    private Trip pickTrip(Route route) {
        List<Trip> open = tripRepository.findByRouteIdAndTripDateAndStatusIn(
                route.getId(), LocalDate.now(),
                List.of(TripStatus.BOARDING, TripStatus.IN_PROGRESS));
        if (!open.isEmpty()) {
            return open.get(0);
        }
        List<TripGpsPoint> latest = pointRepository.findLatestByRouteId(route.getId());
        if (!latest.isEmpty()) {
            return tripRepository.findByIdDetailed(latest.get(0).getTrip().getId());
        }
        return null;
    }

    private boolean isStale(Instant recordedAt, long staleSeconds) {
        return recordedAt == null || recordedAt.isBefore(Instant.now().minusSeconds(staleSeconds));
    }
}
