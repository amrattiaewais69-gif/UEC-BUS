package edu.uec.utms.boarding;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Boarding scans (API.md §13). Every scan answers HTTP 200 with an
 * APPROVED/DENIED envelope — denials carry a machine-readable code and no PII.
 */
@RestController
@RequestMapping("/api/boarding")
public class BoardingController {

    private final BoardingService boardingService;

    public BoardingController(BoardingService boardingService) {
        this.boardingService = boardingService;
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAuthority('" + Permissions.BOARDING_SCAN + "')")
    public ResponseEntity<Envelope<BoardingService.ScanResult>> scan(
            @Valid @RequestBody BoardingService.ScanRequest request) {
        return ResponseEntity.ok(Envelope.ok(boardingService.scan(
                request.tripId(), request.token(), request.deviceInfo())));
    }

    @PostMapping("/employee")
    @PreAuthorize("hasAuthority('" + Permissions.BOARDING_SCAN + "')")
    public ResponseEntity<Envelope<BoardingService.ScanResult>> boardEmployee(
            @Valid @RequestBody BoardingService.EmployeeBoardRequest request) {
        return ResponseEntity.ok(Envelope.ok(boardingService.boardEmployee(
                request.tripId(), request.employeeId(), request.deviceInfo())));
    }

    /** Boarding log for a trip (supervisors + assigned driver). */
    @GetMapping("/trips/{tripId}")
    @PreAuthorize("hasAuthority('" + Permissions.TRIP_MONITOR + "') or hasAuthority('"
            + Permissions.BOARDING_SCAN + "')")
    public ResponseEntity<Envelope<List<BoardingService.BoardingRow>>> tripBoarding(
            @PathVariable UUID tripId) {
        return ResponseEntity.ok(Envelope.ok(boardingService.tripBoarding(tripId)));
    }

    /** Own approved rides (employee dashboard). */
    @GetMapping("/my-rides")
    public ResponseEntity<Envelope<List<BoardingService.MyRide>>> myRides(
            @PageableDefault(size = 20) org.springframework.data.domain.Pageable pageable) {
        return ResponseEntity.ok(Envelope.ok(boardingService.myRides(pageable)));
    }
}
