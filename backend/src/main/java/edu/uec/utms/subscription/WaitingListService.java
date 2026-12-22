package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.CurrentUserProvider;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteStop;
import edu.uec.utms.routing.RouteStopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class WaitingListService {

    private final WaitingListEntryRepository waitingListRepository;
    private final StudentRepository studentRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final SubscriptionPeriodRepository periodRepository;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;

    public WaitingListService(WaitingListEntryRepository waitingListRepository,
                              StudentRepository studentRepository,
                              RouteRepository routeRepository,
                              RouteStopRepository routeStopRepository,
                              SubscriptionPeriodRepository periodRepository,
                              AuditService auditService,
                              CurrentUserProvider currentUserProvider) {
        this.waitingListRepository = waitingListRepository;
        this.studentRepository = studentRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.periodRepository = periodRepository;
        this.auditService = auditService;
        this.currentUserProvider = currentUserProvider;
    }

    public record AddRequest(UUID routeId, UUID pickupPointId, UUID periodId, Integer priority) {}

    @Transactional
    public WaitingListEntry add(AddRequest req) {
        CurrentUser actor = CurrentUser.require();
        Student student = studentRepository.findByUserId(actor.id())
                .orElseThrow(() -> ApiException.notFound("Student profile"));

        Route route = routeRepository.findById(req.routeId())
                .filter(Route::isActive)
                .orElseThrow(() -> ApiException.notFound("Route"));
        SubscriptionPeriod period = periodRepository.findById(req.periodId())
                .filter(SubscriptionPeriod::isActive)
                .orElseThrow(() -> ApiException.notFound("Period"));
        RouteStop stop = null;
        if (req.pickupPointId() != null) {
            stop = routeStopRepository.findById(req.pickupPointId())
                    .orElseThrow(() -> ApiException.notFound("Pickup point"));
            if (!routeStopRepository.existsByRouteIdAndSequence(route.getId(), stop.getSequence())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Pickup point does not belong to route");
            }
        }

        if (waitingListRepository.existsByStudentIdAndSubscriptionPeriodIdAndRouteIdAndStatusIn(
                student.getId(), period.getId(), route.getId(),
                java.util.List.of(WaitingListStatus.WAITING, WaitingListStatus.OFFERED))) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE, "Already on waiting list for this route/period");
        }

        int position = waitingListRepository.nextPosition(route.getId(), period.getId());
        WaitingListEntry entry = new WaitingListEntry();
        entry.setStudent(student);
        entry.setRoute(route);
        entry.setPickupPoint(stop);
        entry.setSubscriptionPeriod(period);
        entry.setRequestedAt(Instant.now());
        entry.setPriority(req.priority() != null ? req.priority() : 0);
        entry.setPosition(position);
        entry.setStatus(WaitingListStatus.WAITING);
        WaitingListEntry saved = waitingListRepository.save(entry);

        auditService.record(AuditAction.WAITING_LIST_JOIN, "waitingListEntry", saved.getId(),
                null, Map.of("routeCode", route.getRouteCode(), "periodId", period.getId()));
        return saved;
    }

    @Transactional(readOnly = true)
    public java.util.List<WaitingListEntry> listOrdered(UUID routeId) {
        return waitingListRepository.findOrdered(routeId, WaitingListStatus.WAITING);
    }
}