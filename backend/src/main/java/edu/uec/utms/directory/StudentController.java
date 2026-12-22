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

import java.util.UUID;

/** Students (API.md §4) + own-profile endpoint for STUDENT role. */
@RestController
@RequestMapping("/api/students")
public class StudentController {

    private final DirectoryService directoryService;

    public StudentController(DirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('" + Permissions.STUDENT_VIEW + "','" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<PageData<DirectoryDtos.StudentResponse>>> list(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(directoryService.listStudents(q, pageable)));
    }

    @GetMapping("/me")
    public ResponseEntity<Envelope<DirectoryDtos.StudentResponse>> me() {
        CurrentUser user = CurrentUser.require();
        return ResponseEntity.ok(Envelope.ok(directoryService.getStudentByUserId(user.id())));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('" + Permissions.STUDENT_VIEW + "','" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.StudentResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(directoryService.getStudent(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.StudentResponse>> create(
            @Valid @RequestBody DirectoryDtos.StudentRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(directoryService.createStudent(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<DirectoryDtos.StudentResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody DirectoryDtos.StudentRequest request) {
        return ResponseEntity.ok(Envelope.ok(directoryService.updateStudent(id, request)));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deactivate(@PathVariable UUID id) {
        directoryService.deactivateStudent(id);
        return ResponseEntity.ok(Envelope.ok());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.STUDENT_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> delete(@PathVariable UUID id) {
        directoryService.deleteStudent(id);
        return ResponseEntity.ok(Envelope.ok());
    }
}
