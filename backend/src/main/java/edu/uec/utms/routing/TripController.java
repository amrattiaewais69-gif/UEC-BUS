package edu.uec.utms.routing;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Trip scheduling & lifecycle (API.md §11). */
@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MONITOR + "')")
    public ResponseEntity<Envelope<PageData<TripService.TripResponse>>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false) UUID routeId,
            @RequestParam(required = false) UUID driverId,
            @PageableDefault(size = 20, sort = "scheduledStart") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(tripService.list(date, status, routeId, driverId, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MONITOR + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(tripService.get(id)));
    }

    /** Trips assigned to the calling driver (driver dashboard). */
    @GetMapping("/my-trips")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<List<TripService.TripResponse>>> myTrips(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = date != null ? date : LocalDate.now();
        return ResponseEntity.ok(Envelope.ok(tripService.myTrips(day)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> schedule(
            @Valid @RequestBody TripService.ScheduleRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(tripService.schedule(request)));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "') or hasAuthority('"
            + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> start(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(tripService.start(id)));
    }

    @PostMapping("/{id}/depart")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "') or hasAuthority('"
            + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> depart(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(tripService.depart(id)));
    }

    @PostMapping("/{id}/arrive")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "') or hasAuthority('"
            + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> arrive(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(tripService.arrive(id)));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "') or hasAuthority('"
            + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> complete(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(tripService.complete(id)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "') or hasAuthority('"
            + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> cancel(
            @PathVariable UUID id, @Valid @RequestBody(required = false) TripService.CancelRequest request) {
        TripService.CancelRequest req = request != null ? request
                : new TripService.CancelRequest("OPERATOR_CANCELLED", null);
        return ResponseEntity.ok(Envelope.ok(tripService.cancel(id, req)));
    }

    @PostMapping("/{id}/reassign")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MANAGE + "')")
    public ResponseEntity<Envelope<TripService.TripResponse>> reassign(
            @PathVariable UUID id, @Valid @RequestBody TripService.ReassignRequest request) {
        return ResponseEntity.ok(Envelope.ok(tripService.reassign(id, request)));
    }
}
