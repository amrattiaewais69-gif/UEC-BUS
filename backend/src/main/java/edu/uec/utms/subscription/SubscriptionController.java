package edu.uec.utms.subscription;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Subscriptions (API.md §7): read, assign bus/pickup, status transitions, cancel. */
@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<PageData<SubscriptionDtos.SubscriptionView>>> page(
            @RequestParam(required = false) SubscriptionStatus status,
            @RequestParam(required = false) UUID routeId,
            @RequestParam(required = false) UUID periodId,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(
                subscriptionService.page(status, routeId, periodId, q, pageable)));
    }

    @GetMapping("/me")
    public ResponseEntity<Envelope<List<SubscriptionDtos.SubscriptionView>>> mine() {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(subscriptionService.mine(actor.id())));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.SubscriptionView>> get(
            @PathVariable UUID id) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(subscriptionService.get(id, actor)));
    }

    @PutMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.SubscriptionView>> assign(
            @PathVariable UUID id, @Valid @RequestBody SubscriptionDtos.AssignRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(subscriptionService.assign(id, request, actor)));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.SubscriptionView>> changeStatus(
            @PathVariable UUID id,
            @Valid @RequestBody SubscriptionDtos.StatusChangeRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(
                Envelope.ok(subscriptionService.changeStatus(id, request, actor)));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Envelope<SubscriptionDtos.SubscriptionView>> cancel(
            @PathVariable UUID id, @Valid @RequestBody SubscriptionDtos.CancelRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(subscriptionService.cancel(id, request, actor)));
    }
}
