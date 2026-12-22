package edu.uec.utms.directory;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.CurrentUser;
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

/** Employees (incl. rider eligibility) and drivers (API.md §4, §20). */
@RestController
@RequestMapping("/api")
public class StaffController {

    private final DirectoryService directoryService;

    public StaffController(DirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    // ------------------------------------------------------------ employees
    @GetMapping("/employees")
    @PreAuthorize("hasAnyAuthority('" + Permissions.EMPLOYEE_MANAGE + "','" + Permissions.STUDENT_VIEW + "','" + Permissions.TRIP_MONITOR + "')")
    public ResponseEntity<Envelope<PageData<DirectoryDtos.EmployeeResponse>>> listEmployees(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(directoryService.listEmployees(q, pageable)));
    }

    @GetMapping("/employees/search-eligible")
    @PreAuthorize("hasAnyAuthority('" + Permissions.EMPLOYEE_MANAGE + "','" + Permissions.BOARDING_SCAN + "')")
    public ResponseEntity<Envelope<List<DirectoryDtos.EmployeeResponse>>> searchEligible(
            @RequestParam String q) {
        return ResponseEntity.ok(Envelope.ok(directoryService.searchEligibleEmployees(q)));
    }

    /** Own employee profile (dashboard). */
    @GetMapping("/employees/me")
    public ResponseEntity<Envelope<DirectoryDtos.EmployeeResponse>> myProfile() {
        return ResponseEntity.ok(Envelope.ok(
                directoryService.getEmployeeByUserId(CurrentUser.require().id())));
    }

    @PostMapping("/employees")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.EmployeeResponse>> createEmployee(
            @Valid @RequestBody DirectoryDtos.EmployeeRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(directoryService.createEmployee(request)));
    }

    @PutMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.EmployeeResponse>> updateEmployee(
            @PathVariable UUID id, @Valid @RequestBody DirectoryDtos.EmployeeRequest request) {
        return ResponseEntity.ok(Envelope.ok(directoryService.updateEmployee(id, request)));
    }

    @PostMapping("/employees/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deactivateEmployee(@PathVariable UUID id) {
        directoryService.deactivateEmployee(id);
        return ResponseEntity.ok(Envelope.ok());
    }

    @DeleteMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deleteEmployee(@PathVariable UUID id) {
        directoryService.deleteEmployee(id);
        return ResponseEntity.ok(Envelope.ok());
    }

    // --------------------------------------------------------------- drivers
    @GetMapping("/drivers")
    // TRIP_OPERATE: bus supervisors (TRIP_OPERATE, no directory rights) may list
    // drivers — they operate those vehicles on their trips (ARCHITECTURE §5).
    @PreAuthorize("hasAnyAuthority('" + Permissions.DRIVER_MANAGE + "','" + Permissions.TRIP_MONITOR + "','" + Permissions.BUS_MANAGE + "','" + Permissions.TRIP_OPERATE + "')")
    public ResponseEntity<Envelope<PageData<DirectoryDtos.DriverResponse>>> listDrivers(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(directoryService.listDrivers(q, pageable)));
    }

    @PostMapping("/drivers")
    @PreAuthorize("hasAuthority('" + Permissions.DRIVER_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.DriverResponse>> createDriver(
            @Valid @RequestBody DirectoryDtos.DriverRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(directoryService.createDriver(request)));
    }

    @PutMapping("/drivers/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DRIVER_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.DriverResponse>> updateDriver(
            @PathVariable UUID id, @Valid @RequestBody DirectoryDtos.DriverRequest request) {
        return ResponseEntity.ok(Envelope.ok(directoryService.updateDriver(id, request)));
    }

    @DeleteMapping("/drivers/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DRIVER_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deleteDriver(@PathVariable UUID id) {
        directoryService.deleteDriver(id);
        return ResponseEntity.ok(Envelope.ok());
    }
}
