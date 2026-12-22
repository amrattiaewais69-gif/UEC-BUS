package edu.uec.utms.notify;

import edu.uec.utms.common.web.Envelope;
import edu.uec.utms.common.web.PageData;
import edu.uec.utms.security.CurrentUser;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/** Own notification history (bodies excluded — QR images are heavy). */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    public record NotificationRow(
            UUID id, String templateCode, String channel, String subject,
            String status, Instant sentAt, Instant createdAt) {}

    @GetMapping("/me")
    public ResponseEntity<Envelope<PageData<NotificationRow>>> mine(
            @PageableDefault(size = 20, sort = "createdAt",
                    direction = org.springframework.data.domain.Sort.Direction.DESC)
            Pageable pageable) {
        CurrentUser actor = CurrentUser.require();
        return ResponseEntity.ok(Envelope.page(notificationRepository
                .findByUserIdOrderByCreatedAtDesc(actor.id(), pageable)
                .map(n -> new NotificationRow(
                        n.getId(), n.getTemplateCode(),
                        n.getChannel() != null ? n.getChannel().name() : null,
                        n.getSubject(),
                        n.getStatus() != null ? n.getStatus().name() : null,
                        n.getSentAt(), n.getCreatedAt()))));
    }
}
