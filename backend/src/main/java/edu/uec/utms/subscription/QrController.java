package edu.uec.utms.subscription;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.security.Permissions;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Boarding QR credential issue / revoke / rotate (API.md §12). */
@RestController
@RequestMapping("/api/qr")
public class QrController {

    private final QrService qrService;

    public QrController(QrService qrService) {
        this.qrService = qrService;
    }

    @PostMapping("/issue")
    @PreAuthorize("hasAuthority('" + Permissions.QR_MANAGE + "')")
    public ResponseEntity<Envelope<QrService.IssueResponse>> issue(
            @Valid @RequestBody QrService.IssueRequest request) {
        return ResponseEntity.status(201).body(Envelope.ok(qrService.issue(request.subscriptionId())));
    }

    @PostMapping("/{id}/revoke")
    @PreAuthorize("hasAuthority('" + Permissions.QR_MANAGE + "')")
    public ResponseEntity<Envelope<QrService.CredentialResponse>> revoke(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) QrService.RevokeRequest request) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(Envelope.ok(qrService.revoke(id, reason)));
    }

    @PostMapping("/{id}/rotate")
    @PreAuthorize("hasAuthority('" + Permissions.QR_MANAGE + "')")
    public ResponseEntity<Envelope<QrService.IssueResponse>> rotate(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(qrService.rotate(id)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.QR_MANAGE + "')")
    public ResponseEntity<Envelope<QrService.CredentialResponse>> get(@PathVariable UUID id) {
        return ResponseEntity.ok(Envelope.ok(qrService.get(id)));
    }

    /** Current student's own active credential (metadata only, no secrets). */
    @GetMapping("/my")
    public ResponseEntity<Envelope<QrService.CredentialResponse>> myCredential() {
        return ResponseEntity.ok(Envelope.ok(qrService.myCredential()));
    }
}
