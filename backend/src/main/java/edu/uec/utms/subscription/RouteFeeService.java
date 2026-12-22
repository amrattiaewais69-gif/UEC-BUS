package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import edu.uec.utms.routing.Route;
import edu.uec.utms.routing.RouteRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Official per-route subscription fees (money discipline). */
@Service
public class RouteFeeService {

    private final RouteFeeRepository feeRepository;
    private final RouteRepository routeRepository;
    private final SubscriptionPeriodRepository periodRepository;
    private final AuditService auditService;

    public RouteFeeService(RouteFeeRepository feeRepository,
                           RouteRepository routeRepository,
                           SubscriptionPeriodRepository periodRepository,
                           AuditService auditService) {
        this.feeRepository = feeRepository;
        this.routeRepository = routeRepository;
        this.periodRepository = periodRepository;
        this.auditService = auditService;
    }

    public record FeeRequest(
            @NotNull UUID routeId,
            @NotNull UUID periodId,
            @NotNull @DecimalMin(value = "0.00") BigDecimal amount,
            @Size(max = 3) String currency,
            Boolean active) {}

    public record FeeResponse(
            UUID id, UUID routeId, String routeCode, String routeName,
            UUID periodId, String periodName,
            BigDecimal amount, String currency, boolean active) {}

    @Transactional(readOnly = true)
    public Page<FeeResponse> list(UUID routeId, UUID periodId, Boolean active, Pageable pageable) {
        Specification<RouteFee> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (routeId != null) {
                predicates.add(cb.equal(root.get("route").get("id"), routeId));
            }
            if (periodId != null) {
                predicates.add(cb.equal(root.get("subscriptionPeriod").get("id"), periodId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return feeRepository.findAll(spec, pageable).map(RouteFeeService::toResponse);
    }

    @Transactional(readOnly = true)
    public FeeResponse get(UUID id) {
        return toResponse(feeRepository.findByIdDetailed(id)
                .orElseThrow(() -> ApiException.notFound("Route fee")));
    }

    /** Active fee for one (route x period), empty when not priced yet. */
    @Transactional(readOnly = true)
    public java.util.Optional<FeeResponse> lookup(UUID routeId, UUID periodId) {
        return feeRepository.findByRouteIdAndSubscriptionPeriodIdAndActiveTrue(routeId, periodId)
                .map(RouteFeeService::toResponse);
    }

    @Transactional
    public FeeResponse upsert(FeeRequest req) {
        Route route = routeRepository.findById(req.routeId())
                .filter(Route::isActive)
                .orElseThrow(() -> ApiException.notFound("Route"));
        SubscriptionPeriod period = periodRepository.findById(req.periodId())
                .orElseThrow(() -> ApiException.notFound("Period"));
        if (req.amount() == null || req.amount().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Fee amount must be zero or positive.");
        }
        // one row per (route x period), reactivated in place (unique index)
        RouteFee fee = feeRepository
                .findByRouteIdAndSubscriptionPeriodId(route.getId(), period.getId())
                .orElseGet(() -> {
                    RouteFee created = new RouteFee();
                    created.setRoute(route);
                    created.setSubscriptionPeriod(period);
                    return created;
                });
        fee.setAmount(req.amount());
        fee.setCurrency(req.currency() != null && !req.currency().isBlank()
                ? req.currency().trim().toUpperCase() : "EGP");
        fee.setActive(req.active() == null || req.active());
        try {
            fee = feeRepository.saveAndFlush(fee);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A fee already exists for this route and period.");
        }
        auditService.record(AuditAction.PERIOD_UPDATE, "RouteFee", fee.getId(),
                null, Map.of("routeId", route.getId().toString(),
                        "periodId", period.getId().toString(),
                        "amount", fee.getAmount().toString()));
        return toResponse(fee);
    }

    public static FeeResponse toResponse(RouteFee f) {
        return new FeeResponse(
                f.getId(), f.getRoute().getId(), f.getRoute().getRouteCode(), f.getRoute().getRouteName(),
                f.getSubscriptionPeriod().getId(), f.getSubscriptionPeriod().getName(),
                f.getAmount(), f.getCurrency(), f.isActive());
    }
}
