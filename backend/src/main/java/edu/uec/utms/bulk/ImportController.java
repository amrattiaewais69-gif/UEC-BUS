package edu.uec.utms.bulk;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * CSV bulk import (API.md §12): preview validates without writing, commit
 * persists valid rows and skips the rest with reasons.
 */
@RestController
@RequestMapping("/api/imports")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @PostMapping(value = "/students/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.PreviewResult>> previewStudents(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.previewStudents(file)));
    }

    @PostMapping(value = "/students/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.CommitResult>> commitStudents(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.commitStudents(file)));
    }

    @PostMapping(value = "/employees/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.PreviewResult>> previewEmployees(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.previewEmployees(file)));
    }

    @PostMapping(value = "/employees/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.CommitResult>> commitEmployees(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.commitEmployees(file)));
    }

    @PostMapping(value = "/buses/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.PreviewResult>> previewBuses(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.previewBuses(file)));
    }

    @PostMapping(value = "/buses/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.BUS_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.CommitResult>> commitBuses(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.commitBuses(file)));
    }

    @PostMapping(value = "/routes/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.PreviewResult>> previewRoutes(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.previewRoutes(file)));
    }

    @PostMapping(value = "/routes/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('" + Permissions.ROUTE_MANAGE + "')")
    public ResponseEntity<Envelope<ImportService.CommitResult>> commitRoutes(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Envelope.ok(importService.commitRoutes(file)));
    }
}
