package edu.uec.utms.subscription;

import edu.uec.utms.security.CurrentUser;
import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/waiting-list")
public class WaitingListController {

    private final WaitingListService waitingListService;

    public WaitingListController(WaitingListService waitingListService) {
        this.waitingListService = waitingListService;
    }

    public record JoinRequest(
            @NotNull UUID routeId,
            UUID pickupPointId,
            @NotNull UUID periodId,
            @Min(0) Integer priority) {}

    @PostMapping("/join")
    @PreAuthorize("hasAuthority('" + Permissions.APPLICATION_REVIEW + "') or hasAuthority('" + Permissions.SUBSCRIPTION_MANAGE + "') or true")
    public ResponseEntity<Envelope<WaitingListEntry>> join(@Valid @RequestBody JoinRequest request) {
        WaitingListEntry entry = waitingListService.add(new WaitingListService.AddRequest(
                request.routeId(), request.pickupPointId(), request.periodId(), request.priority()));
        return ResponseEntity.status(HttpStatus.CREATED).body(Envelope.ok(entry));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.WAITING_LIST_MANAGE + "')")
    public Envelope<java.util.List<WaitingListEntry>> list(@RequestParam UUID routeId) {
        return Envelope.ok(waitingListService.listOrdered(routeId));
    }
}