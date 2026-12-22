package edu.uec.utms.tracking;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

/** GPS ingestion + live readings (API.md §11). */
@RestController
@RequestMapping("/api")
public class TrackingController {

    private final GpsService gpsService;

    public TrackingController(GpsService gpsService) {
        this.gpsService = gpsService;
    }

    /** Driver device posts a fix (rate-limited: 30/min). */
    @PostMapping("/gps/location")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_OPERATE + "') or hasAuthority('"
            + Permissions.TRIP_MANAGE + "')")
    public ResponseEntity<Envelope<GpsService.LocationResponse>> ingest(
            @Valid @RequestBody GpsService.LocationRequest request) {
        return ResponseEntity.accepted().body(Envelope.ok(gpsService.ingest(request)));
    }

    /** Every bus with a known position (operations center). */
    @GetMapping("/buses/live")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MONITOR + "')")
    public ResponseEntity<Envelope<List<GpsService.LiveBus>>> live() {
        return ResponseEntity.ok(Envelope.ok(gpsService.live()));
    }

    /** One bus position (students: own route's bus only, enforced in service). */
    @GetMapping("/buses/{id}/location")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Envelope<GpsService.BusPosition>> busLocation(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(gpsService.busPosition(id)));
    }

    /** ETA per stop; tripId optional (latest relevant trip is picked). */
    @GetMapping("/routes/{id}/eta")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Envelope<EtaService.EtaResult>> eta(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID tripId) {
        return ResponseEntity.ok(Envelope.ok(gpsService.eta(id, tripId)));
    }

    /** GPS trail for a trip, chronological (operations center map overlay). */
    @GetMapping("/trips/{id}/track")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MONITOR + "') or hasAuthority('"
            + Permissions.TRIP_MANAGE + "') or hasAuthority('" + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<List<GpsService.TrailPoint>>> track(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "200") @Min(1) @Max(1000) int limit) {
        return ResponseEntity.ok(Envelope.ok(gpsService.trail(id, limit)));
    }
}
