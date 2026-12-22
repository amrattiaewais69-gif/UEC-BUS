package edu.uec.utms.identity;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Roles & permission catalog (for admin UI). */
@RestController
@RequestMapping("/api")
public class RoleController {

    private final UserService userService;

    public RoleController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<List<UserDtos.RoleDto>>> roles() {
        return ResponseEntity.ok(Envelope.ok(userService.roles()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    public ResponseEntity<Envelope<List<UserDtos.PermissionDto>>> permissions() {
        return ResponseEntity.ok(Envelope.ok(userService.permissions()));
    }
}
