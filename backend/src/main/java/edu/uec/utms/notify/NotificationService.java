package edu.uec.utms.notify;

import edu.uec.utms.identity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final EmailService emailService;

    public NotificationService(NotificationRepository notificationRepository, EmailService emailService) {
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
    }

    @Transactional
    public Notification persistAndSend(User user, String templateCode, String subject, String body) {
        return persistAndSendInline(user, templateCode, subject, body, Map.of());
    }

    @Transactional
    public Notification persistAndSendInline(User user, String templateCode, String subject,
                                             String body, Map<String, byte[]> inlineImages) {
        Notification n = new Notification();
        n.setUser(user);
        n.setTemplateCode(templateCode);
        n.setSubject(subject);
        n.setBody(body);
        n.setChannel(Notification.Channel.EMAIL);
        n.setStatus(Notification.Status.PENDING);
        n.setAttempts(0);
        n = notificationRepository.save(n);
        try {
            emailService.sendWithInline(user.getEmail(), subject, body, inlineImages);
            n.setStatus(Notification.Status.SENT);
            n.setSentAt(Instant.now());
        } catch (Exception e) {
            n.setStatus(Notification.Status.FAILED);
            n.setLastError(e.getMessage() != null && e.getMessage().length() > 512
                    ? e.getMessage().substring(0, 512) : e.getMessage());
            n.setAttempts(n.getAttempts() + 1);
            log.warn("Notification send failed for {}: {}", user.getEmail(), e.toString());
        }
        return notificationRepository.save(n);
    }
}