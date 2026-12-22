package edu.uec.utms.subscription;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Seat allocation engine runs (API.md §15). */
@RestController
@RequestMapping("/api/allocations")
public class AllocationController {

    private final AllocationService allocationService;

    public AllocationController(AllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @PostMapping("/run")
    @PreAuthorize("hasAuthority('" + Permissions.WAITING_LIST_MANAGE + "')")
    public ResponseEntity<Envelope<AllocationService.AllocationResult>> allocate(
            @Valid @RequestBody AllocationService.RunRequest request) {
        return ResponseEntity.ok(Envelope.ok(
                allocationService.allocate(request.routeId(), request.periodId())));
    }

    @PostMapping("/replay")
    @PreAuthorize("hasAuthority('" + Permissions.WAITING_LIST_MANAGE + "')")
    public ResponseEntity<Envelope<AllocationService.ReplayResult>> replay(
            @Valid @RequestBody AllocationService.RunRequest request) {
        return ResponseEntity.ok(Envelope.ok(
                allocationService.replay(request.routeId(), request.periodId())));
    }
}
