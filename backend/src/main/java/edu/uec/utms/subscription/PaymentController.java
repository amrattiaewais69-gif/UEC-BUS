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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Payment verification queue (API.md §9): list, detail, confirm, reject. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.PAYMENT_VIEW + "')")
    public ResponseEntity<Envelope<PageData<SubscriptionDtos.PaymentView>>> page(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID routeId,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(
                Envelope.page(paymentService.page(status, q, routeId, null, pageable)));
    }

    /** Payment history for one student (API.md §7). */
    @GetMapping("/history")
    @PreAuthorize("hasAuthority('" + Permissions.PAYMENT_VIEW + "')")
    public ResponseEntity<Envelope<PageData<SubscriptionDtos.PaymentView>>> history(
            @RequestParam UUID studentId,
            @RequestParam(required = false) PaymentStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(
                Envelope.page(paymentService.page(status, null, null, studentId, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.PAYMENT_VIEW + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.PaymentView>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(paymentService.get(id)));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('" + Permissions.PAYMENT_CONFIRM + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.PaymentView>> confirm(
            @PathVariable UUID id,
            @Valid @RequestBody SubscriptionDtos.PaymentConfirmRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(paymentService.confirm(id, request, actor)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('" + Permissions.PAYMENT_CONFIRM + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.PaymentView>> reject(
            @PathVariable UUID id,
            @Valid @RequestBody SubscriptionDtos.PaymentRejectRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(paymentService.reject(id, request, actor)));
    }
}
