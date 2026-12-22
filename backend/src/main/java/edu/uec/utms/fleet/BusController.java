package edu.uec.utms.fleet;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

/** Buses (API.md §5). */
@RestController
@RequestMapping("/api/buses")
public class BusController {

    private final BusService busService;

    public BusController(BusService busService) {
        this.busService = busService;
    }

    @GetMapping
    public ResponseEntity<Envelope<PageData<BusService.BusResponse>>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) BusStatus status,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "busNumber") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(busService.list(q, status, active, pageable)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Envelope<BusService.BusResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(busService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<BusService.BusResponse>> create(
            @Valid @RequestBody BusService.BusRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(busService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<BusService.BusResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody BusService.BusRequest request) {
        return ResponseEntity.ok(Envelope.ok(busService.update(id, request)));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<BusService.BusResponse>> changeStatus(
            @PathVariable UUID id, @RequestBody BusStatus status) {
        return ResponseEntity.ok(Envelope.ok(busService.changeStatus(id, status)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> delete(@PathVariable UUID id) {
        busService.delete(id);
        return ResponseEntity.ok(Envelope.ok());
    }
}
