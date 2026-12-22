package edu.uec.utms.identity;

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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** User administration (API.md §3). */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<PageData<UserDtos.UserSummary>>> list(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt",
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(Envelope.page(userService.list(q, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<UserDtos.UserSummary>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(userService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<UserDtos.UserSummary>> create(
            @Valid @RequestBody UserDtos.CreateUserRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(userService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<UserDtos.UserSummary>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UserDtos.UpdateUserRequest request) {
        return ResponseEntity.ok(Envelope.ok(userService.update(id, request)));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<Void>> deactivate(@PathVariable UUID id) {
        userService.deactivate(id, CurrentUser.require());
        return ResponseEntity.ok(Envelope.ok());
    }
}
