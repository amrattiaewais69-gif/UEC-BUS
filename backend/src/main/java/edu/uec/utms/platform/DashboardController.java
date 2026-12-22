package edu.uec.utms.platform;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard KPIs (API.md §12). */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('" + Permissions.DASHBOARD_VIEW + "')")
    public ResponseEntity<Envelope<DashboardService.DashboardSummary>> summary() {
        return ResponseEntity.ok(Envelope.ok(dashboardService.summary()));
    }
}
