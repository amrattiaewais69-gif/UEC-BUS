package edu.uec.utms.routing;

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

import java.util.List;
import java.util.UUID;

/** Routes & pickup points (API.md §5). */
@RestController
@RequestMapping("/api/routes")
public class RouteController {

    private final RouteService routeService;
    private final RouteAssignmentService assignmentService;

    public RouteController(RouteService routeService, RouteAssignmentService assignmentService) {
        this.routeService = routeService;
        this.assignmentService = assignmentService;
    }

    @GetMapping
    public ResponseEntity<Envelope<PageData<RouteService.RouteResponse>>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "routeCode") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(routeService.list(q, active, pageable)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Envelope<RouteService.RouteResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(routeService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<RouteService.RouteResponse>> create(
            @Valid @RequestBody RouteService.RouteRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(routeService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<RouteService.RouteResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody RouteService.RouteRequest request) {
        return ResponseEntity.ok(Envelope.ok(routeService.update(id, request)));
    }

    @GetMapping("/{id}/stops")
    public ResponseEntity<Envelope<List<RouteService.StopResponse>>> listStops(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(Envelope.ok(routeService.listStops(id, activeOnly)));
    }

    @PostMapping("/{id}/stops")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<RouteService.StopResponse>> createStop(
            @PathVariable UUID id, @Valid @RequestBody RouteService.StopRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(routeService.createStop(id, request)));
    }

    @PutMapping("/{id}/stops/{stopId}")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<RouteService.StopResponse>> updateStop(
            @PathVariable UUID id, @PathVariable UUID stopId,
            @Valid @RequestBody RouteService.StopRequest request) {
        return ResponseEntity.ok(Envelope.ok(routeService.updateStop(id, stopId, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> delete(@PathVariable UUID id) {
        routeService.delete(id);
        return ResponseEntity.ok(Envelope.ok());
    }

    // ----------------------------------------------------------- assignments
    @GetMapping("/{id}/assignments")
    public ResponseEntity<Envelope<List<RouteAssignmentService.AssignmentResponse>>> listAssignments(
            @PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(assignmentService.list(id)));
    }

    @PostMapping("/{id}/assignments")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<RouteAssignmentService.AssignmentResponse>> createAssignment(
            @PathVariable UUID id, @Valid @RequestBody RouteAssignmentService.AssignmentRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(assignmentService.create(id, request)));
    }

    @DeleteMapping("/{id}/assignments/{assignmentId}")
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deleteAssignment(
            @PathVariable UUID id, @PathVariable UUID assignmentId) {
        assignmentService.delete(id, assignmentId);
        return ResponseEntity.ok(Envelope.ok());
    }
}
