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

import java.util.List;
import java.util.UUID;

/** Transportation applications (API.md §6): student submit, manager review. */
@RestController
@RequestMapping("/api/transport/applications")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.APPLICATION_REVIEW + "')")
    public ResponseEntity<Envelope<PageData<SubscriptionDtos.ApplicationResponse>>> page(
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(
                Envelope.page(applicationService.list(status, q, pageable)));
    }

    @GetMapping("/me")
    public ResponseEntity<Envelope<List<SubscriptionDtos.ApplicationResponse>>> mine() {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(applicationService.listMine(actor)));
    }

    @PostMapping
    public ResponseEntity<Envelope<SubscriptionDtos.ApplicationResponse>> submit(
            @Valid @RequestBody SubscriptionDtos.ApplicationSubmitRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.status(201)
                .body(Envelope.ok(applicationService.submit(request, actor)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('" + Permissions.APPLICATION_REVIEW + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.ApplicationResponse>> approve(
            @PathVariable UUID id,
            @Valid @RequestBody SubscriptionDtos.ApplicationReviewRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(applicationService.approve(id, request, actor)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('" + Permissions.APPLICATION_REVIEW + "')")
    public ResponseEntity<Envelope<SubscriptionDtos.ApplicationResponse>> reject(
            @PathVariable UUID id,
            @Valid @RequestBody SubscriptionDtos.ApplicationRejectRequest request) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(
                Envelope.ok(applicationService.reject(id, request.reason(), actor)));
    }
}
