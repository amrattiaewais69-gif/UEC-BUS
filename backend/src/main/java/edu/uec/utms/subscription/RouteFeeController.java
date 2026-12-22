package edu.uec.utms.subscription;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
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

/** Official per-route subscription fees (money discipline). */
@RestController
@RequestMapping("/api/route-fees")
public class RouteFeeController {

    private final RouteFeeService feeService;

    public RouteFeeController(RouteFeeService feeService) {
        this.feeService = feeService;
    }

    @GetMapping
    public ResponseEntity<Envelope<PageData<RouteFeeService.FeeResponse>>> list(
            @RequestParam(required = false) UUID routeId,
            @RequestParam(required = false) UUID periodId,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(feeService.list(routeId, periodId, active, pageable)));
    }

    /** Single priced fee for a (route x period); 404 when not priced yet. */
    @GetMapping("/lookup")
    public ResponseEntity<Envelope<RouteFeeService.FeeResponse>> lookup(
            @RequestParam UUID routeId,
            @RequestParam UUID periodId) {
        return ResponseEntity.ok(Envelope.ok(feeService.lookup(routeId, periodId)
                .orElseThrow(() -> edu.uec.utms.common.error.ApiException.notFound("Route fee"))));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<RouteFeeService.FeeResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(feeService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "')")
    public ResponseEntity<Envelope<RouteFeeService.FeeResponse>> upsert(
            @Valid @RequestBody RouteFeeService.FeeRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(feeService.upsert(request)));
    }
}
