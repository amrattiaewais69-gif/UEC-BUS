package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.directory.Student;
import edu.uec.utms.directory.StudentRepository;
import edu.uec.utms.platform.SettingService;
import edu.uec.utms.routing.RouteRepository;
import edu.uec.utms.routing.RouteService;
import edu.uec.utms.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Transportation applications: submit (student), review (manager),
 * approve -> Subscription(PENDING_PAYMENT) + Payment(UNVERIFIED).
 */
@Service
public class ApplicationService {

    private final SubscriptionApplicationRepository applicationRepository;
    private final StudentRepository studentRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepositoryHolder stopRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PaymentRepository paymentRepository;
    private final SubscriptionPeriodRepository periodRepository;
    private final RouteService routeService;
    private final SettingService settingService;
    private final AuditService auditService;
    private final edu.uec.utms.fleet.BusRepository busRepository;
    private final RouteFeeRepository feeRepository;

    public ApplicationService(SubscriptionApplicationRepository applicationRepository,
                              StudentRepository studentRepository,
                              RouteRepository routeRepository,
                              edu.uec.utms.routing.RouteStopRepository stopRepository,
                              SubscriptionRepository subscriptionRepository,
                              PaymentRepository paymentRepository,
                              SubscriptionPeriodRepository periodRepository,
                              RouteService routeService,
                              SettingService settingService,
                              AuditService auditService,
                              edu.uec.utms.fleet.BusRepository busRepository,
                               RouteFeeRepository feeRepository) {
        this.applicationRepository = applicationRepository;
        this.studentRepository = studentRepository;
        this.routeRepository = routeRepository;
        this.stopRepository = new RouteStopRepositoryHolder(stopRepository);
        this.subscriptionRepository = subscriptionRepository;
        this.paymentRepository = paymentRepository;
        this.periodRepository = periodRepository;
        this.routeService = routeService;
        this.settingService = settingService;
        this.auditService = auditService;
        this.busRepository = busRepository;
        this.feeRepository = feeRepository;
    }

    /** Small holder so the constructor signature stays readable. */
    private record RouteStopRepositoryHolder(edu.uec.utms.routing.RouteStopRepository repo) {}

    // --------------------------------------------------------------- submit
    @Transactional
    public SubscriptionDtos.ApplicationResponse submit(
            SubscriptionDtos.ApplicationSubmitRequest request, CurrentUser actor) {
        Student student = studentRepository.findByUserId(actor.id())
                .orElseThrow(() -> ApiException.notFound("Student profile"));

        SubscriptionPeriod period = periodRepository.findById(request.periodId())
                .orElseThrow(() -> ApiException.notFound("Subscription period"));
        if (!period.isActive()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The selected subscription period is not open.");
        }
        var route = routeRepository.findById(request.routeId())
                .orElseThrow(() -> ApiException.notFound("Route"));
        if (!route.isActive()) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The selected route is not active.");
        }
        if (request.pickupPointId() != null) {
            routeService.assertStopBelongsToRoute(route.getId(), request.pickupPointId());
        }
        if (request.customPickupRequested()
                && (request.customLocation() == null || request.customLocation().isBlank())
                && (request.customAddress() == null || request.customAddress().isBlank())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Provide a location or address for the custom pickup request.");
        }
        if (subscriptionRepository.findLive(student.getId(), period.getId()).isPresent()) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "You already have an active subscription for this period.");
        }

        SubscriptionApplication application = new SubscriptionApplication();
        application.setStudent(student);
        application.setSubscriptionPeriod(period);
        application.setRoute(route);
        if (request.pickupPointId() != null) {
            application.setPickupPoint(stopRepository.repo().findById(request.pickupPointId())
                    .orElseThrow(() -> ApiException.notFound("Pickup point")));
        }
        application.setCustomPickupRequested(request.customPickupRequested());
        application.setCustomLocation(request.customLocation());
        application.setCustomAddress(request.customAddress());
        application.setCustomLatitude(request.customLatitude());
        application.setCustomLongitude(request.customLongitude());
        application.setMobile(request.mobile());
        application.setNotes(request.notes());
        SubscriptionApplication saved = applicationRepository.save(application);
        auditService.record(AuditAction.APPLICATION_SUBMIT, "SubscriptionApplication",
                saved.getId(), null, MapSnap.of("routeId", route.getId()));
        return toResponse(saved);
    }

    // ----------------------------------------------------------------- read
    @Transactional(readOnly = true)
    public List<SubscriptionDtos.ApplicationResponse> listMine(CurrentUser actor) {
        return applicationRepository.findByUser(actor.id()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Page<SubscriptionDtos.ApplicationResponse> list(ApplicationStatus status, String q,
                                                           Pageable pageable) {
        String needle = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
        return applicationRepository.search(status, needle, pageable).map(this::toResponse);
    }

    // --------------------------------------------------------------- review
    @Transactional
    public SubscriptionDtos.ApplicationResponse approve(UUID id,
            SubscriptionDtos.ApplicationReviewRequest request, CurrentUser actor) {
        SubscriptionApplication application = applicationRepository.findByIdDetailed(id)
                .orElseThrow(() -> ApiException.notFound("Application"));
        if (application.getStatus() != ApplicationStatus.PENDING_TRANSPORT_REVIEW) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only pending applications can be approved.");
        }

        // pickup point: provided by manager > application's > required if custom request
        edu.uec.utms.routing.RouteStop pickup = null;
        if (request.pickupPointId() != null) {
            routeService.assertStopBelongsToRoute(application.getRoute().getId(),
                    request.pickupPointId());
            pickup = stopRepository.repo().findById(request.pickupPointId())
                    .orElseThrow(() -> ApiException.notFound("Pickup point"));
        } else if (application.getPickupPoint() != null) {
            pickup = application.getPickupPoint();
        }
        if (pickup == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Assign a pickup point when approving (custom requests need an assigned stop).",
                    java.util.List.of(new edu.uec.utms.common.web.Envelope.FieldError(
                            "pickupPointId", "a pickup point is required to approve")),
                    null);
        }

        application.setStatus(ApplicationStatus.APPROVED);
        application.setPickupPoint(pickup);
        application.setReviewNote(request.notes());
        application.setReviewedBy(actor.id());
        application.setReviewedAt(Instant.now());
        applicationRepository.save(application);
        auditService.record(AuditAction.APPLICATION_APPROVE, "SubscriptionApplication", id);

        // create subscription + payment
        Subscription subscription = new Subscription();
        subscription.setStudent(application.getStudent());
        subscription.setSubscriptionPeriod(application.getSubscriptionPeriod());
        subscription.setRoute(application.getRoute());
        subscription.setPickupPoint(pickup);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setStartDate(application.getSubscriptionPeriod().getStartDate());
        subscription.setEndDate(application.getSubscriptionPeriod().getEndDate());
        subscription.setApprovedAt(Instant.now());
        subscription.setApprovedBy(actor.id());
        if (request.busId() != null) {
            edu.uec.utms.fleet.Bus bus = busRepository.findById(request.busId())
                    .orElseThrow(() -> ApiException.notFound("Bus"));
            if (!bus.isActive()) {
                throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                        "The selected bus is inactive.");
            }
            subscription.setBus(bus);
        }
        // snapshot the official route fee (when priced) for payment validation
        feeRepository.findByRouteIdAndSubscriptionPeriodIdAndActiveTrue(
                        subscription.getRoute().getId(),
                        subscription.getSubscriptionPeriod().getId())
                .ifPresent(fee -> subscription.setFeeAmount(fee.getAmount()));
        Subscription savedSubscription = subscriptionRepository.save(subscription);
        auditService.record(AuditAction.SUBSCRIPTION_CREATE, "Subscription",
                savedSubscription.getId());

        Payment payment = new Payment();
        payment.setSubscription(savedSubscription);
        payment.setAmount(BigDecimal.valueOf(
                settingService.getLong("subscription.default_fee", 0L)));
        payment.setStatus(PaymentStatus.UNVERIFIED);
        paymentRepository.save(payment);

        return toResponse(application);
    }

    @Transactional
    public SubscriptionDtos.ApplicationResponse reject(UUID id, String reason, CurrentUser actor) {
        SubscriptionApplication application = applicationRepository.findByIdDetailed(id)
                .orElseThrow(() -> ApiException.notFound("Application"));
        if (application.getStatus() != ApplicationStatus.PENDING_TRANSPORT_REVIEW) {
            throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only pending applications can be rejected.");
        }
        application.setStatus(ApplicationStatus.REJECTED);
        application.setReviewNote(reason);
        application.setReviewedBy(actor.id());
        application.setReviewedAt(Instant.now());
        SubscriptionApplication saved = applicationRepository.save(application);
        auditService.record(AuditAction.APPLICATION_REJECT, "SubscriptionApplication", id,
                null, MapSnap.of("reason", reason));
        return toResponse(saved);
    }

    // --------------------------------------------------------------- mapper
    private SubscriptionDtos.ApplicationResponse toResponse(SubscriptionApplication a) {
        return new SubscriptionDtos.ApplicationResponse(
                a.getId(), a.getStudent().getId(), a.getStudent().getStudentNumber(),
                a.getStudent().getFullName(), a.getStudent().getFaculty().getName(),
                a.getSubscriptionPeriod().getId(), a.getSubscriptionPeriod().getName(),
                a.getRoute().getId(), a.getRoute().getRouteCode(), a.getRoute().getRouteName(),
                a.getPickupPoint() == null ? null : a.getPickupPoint().getId(),
                a.getPickupPoint() == null ? null : a.getPickupPoint().getStopName(),
                a.isCustomPickupRequested(), a.getCustomLocation(), a.getCustomAddress(),
                a.getMobile(), a.getNotes(), a.getStatus(), a.getReviewNote(),
                a.getStatus() == ApplicationStatus.REJECTED ? a.getReviewNote() : null,
                a.getReviewedAt(), a.getCreatedAt());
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
