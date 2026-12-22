package edu.uec.utms.subscription;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Subscription periods (API.md §6): catalogue CRUD. */
@RestController
@RequestMapping("/api/subscription-periods")
public class PeriodController {

    private final PeriodService periodService;

    public PeriodController(PeriodService periodService) {
        this.periodService = periodService;
    }

    @GetMapping
    public ResponseEntity<Envelope<PageData<SubscriptionDtos.PeriodResponse>>> page(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "startDate") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(periodService.list(q, pageable)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.PeriodResponse>> create(
            @Valid @RequestBody SubscriptionDtos.PeriodRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(periodService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.PeriodResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody SubscriptionDtos.PeriodRequest request) {
        return ResponseEntity.ok(Envelope.ok(periodService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> delete(@PathVariable UUID id) {
        periodService.delete(id);
        return ResponseEntity.ok(Envelope.ok());
    }
}
