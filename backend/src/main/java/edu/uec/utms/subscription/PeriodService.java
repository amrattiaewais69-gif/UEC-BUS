package edu.uec.utms.subscription;

import edu.uec.utms.common.audit.AuditAction;
import edu.uec.utms.common.audit.AuditService;
import edu.uec.utms.common.error.ApiException;
import edu.uec.utms.common.error.ErrorCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/** Subscription periods: catalogue rows the student applies against. */
@Service
public class PeriodService {

    private final SubscriptionPeriodRepository periods;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionApplicationRepository applications;
    private final AuditService auditService;

    public PeriodService(SubscriptionPeriodRepository periods,
                         SubscriptionRepository subscriptions,
                         SubscriptionApplicationRepository applications,
                         AuditService auditService) {
        this.periods = periods;
        this.subscriptions = subscriptions;
        this.applications = applications;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<SubscriptionDtos.PeriodResponse> list(String q, Pageable pageable) {
        String needle = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
        return periods.search(needle, pageable).map(this::toResponse);
    }

    @Transactional
    public SubscriptionDtos.PeriodResponse create(SubscriptionDtos.PeriodRequest request) {
        validateDates(request);
        if (periods.existsByNameIgnoreCase(request.name().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A subscription period with this name already exists.");
        }
        SubscriptionPeriod period = new SubscriptionPeriod();
        apply(period, request);
        SubscriptionPeriod saved = periods.save(period);
        auditService.record(AuditAction.PERIOD_CREATE, "SubscriptionPeriod", saved.getId(),
                null, SubscriptionService.MapSnap.of("name", saved.getName()));
        return toResponse(saved);
    }

    @Transactional
    public SubscriptionDtos.PeriodResponse update(UUID id,
                                                  SubscriptionDtos.PeriodRequest request) {
        SubscriptionPeriod period = require(id);
        validateDates(request);
        if (!period.getName().equalsIgnoreCase(request.name().trim())
                && periods.existsByNameIgnoreCase(request.name().trim())) {
            throw new ApiException(ErrorCode.DUPLICATE_RESOURCE,
                    "A subscription period with this name already exists.");
        }
        apply(period, request);
        SubscriptionPeriod saved = periods.save(period);
        auditService.record(AuditAction.PERIOD_UPDATE, "SubscriptionPeriod", id);
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID id) {
        SubscriptionPeriod period = require(id);
        if (subscriptions.existsBySubscriptionPeriodId(id)
                || applications.existsBySubscriptionPeriodId(id)) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "This period is referenced by subscriptions or applications and cannot be deleted.");
        }
        periods.delete(period);
        auditService.record(AuditAction.PERIOD_DELETE, "SubscriptionPeriod", id, period.getName(),
                null);
    }

    // -------------------------------------------------------------- helpers
    private void validateDates(SubscriptionDtos.PeriodRequest request) {
        if (!request.endDate().isAfter(request.startDate())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "The end date must be after the start date.",
                    java.util.List.of(new edu.uec.utms.common.web.Envelope.FieldError(
                            "endDate", "must be after the start date")),
                    null);
        }
    }

    private void apply(SubscriptionPeriod period, SubscriptionDtos.PeriodRequest request) {
        period.setName(request.name().trim());
        period.setStartDate(request.startDate());
        period.setEndDate(request.endDate());
        if (request.active() != null) {
            period.setActive(request.active());
        }
    }

    private SubscriptionPeriod require(UUID id) {
        return periods.findById(id).orElseThrow(() -> ApiException.notFound("Subscription period"));
    }

    private SubscriptionDtos.PeriodResponse toResponse(SubscriptionPeriod p) {
        return new SubscriptionDtos.PeriodResponse(p.getId(), p.getName(), p.getStartDate(),
                p.getEndDate(), p.isActive());
    }
}
