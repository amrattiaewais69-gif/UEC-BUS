package edu.uec.utms.directory;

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

/** Faculties & departments (API.md §4). */
@RestController
@RequestMapping("/api")
public class ReferenceController {

    private final DirectoryService directoryService;

    public ReferenceController(DirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    // ------------------------------------------------------------- faculties
    @GetMapping("/faculties")
    public ResponseEntity<Envelope<PageData<DirectoryDtos.ReferenceResponse>>> listFaculties(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 50, sort = "name") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(directoryService.listFaculties(q, pageable)));
    }

    @PostMapping("/faculties")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.ReferenceResponse>> createFaculty(
            @Valid @RequestBody DirectoryDtos.ReferenceRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(directoryService.createFaculty(request)));
    }

    @PutMapping("/faculties/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.ReferenceResponse>> updateFaculty(
            @PathVariable UUID id, @Valid @RequestBody DirectoryDtos.ReferenceRequest request) {
        return ResponseEntity.ok(Envelope.ok(directoryService.updateFaculty(id, request)));
    }

    @DeleteMapping("/faculties/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deleteFaculty(@PathVariable UUID id) {
        directoryService.deleteFaculty(id);
        return ResponseEntity.ok(Envelope.ok());
    }

    // ----------------------------------------------------------- departments
    @GetMapping("/departments")
    public ResponseEntity<Envelope<PageData<DirectoryDtos.ReferenceResponse>>> listDepartments(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 50, sort = "name") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(directoryService.listDepartments(q, pageable)));
    }

    @PostMapping("/departments")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.ReferenceResponse>> createDepartment(
            @Valid @RequestBody DirectoryDtos.ReferenceRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(directoryService.createDepartment(request)));
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.ReferenceResponse>> updateDepartment(
            @PathVariable UUID id, @Valid @RequestBody DirectoryDtos.ReferenceRequest request) {
        return ResponseEntity.ok(Envelope.ok(directoryService.updateDepartment(id, request)));
    }

    @DeleteMapping("/departments/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.DIRECTORY_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deleteDepartment(@PathVariable UUID id) {
        directoryService.deleteDepartment(id);
        return ResponseEntity.ok(Envelope.ok());
    }
}
