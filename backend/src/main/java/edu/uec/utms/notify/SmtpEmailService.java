package edu.uec.utms.notify;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * SMTP provider — active when spring.mail.host (MAIL_HOST) is configured.
 * Sends real HTML mail (MimeMessage); images attached inline so Outlook and
 * Gmail render them (data: URIs are stripped by most clients).
 * Failures are logged, never propagated into business transactions.
 */
@Service
@ConditionalOnExpression("'${spring.mail.host:}' != ''")
public class SmtpEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailService.class);

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailService(JavaMailSender mailSender,
                            @org.springframework.beans.factory.annotation.Value("${app.mail-from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String htmlBody) {
        sendWithInline(to, subject, htmlBody, Map.of());
    }

    @Override
    public void sendWithInline(String to, String subject, String htmlBody,
                               Map<String, byte[]> inlineImages) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            for (Map.Entry<String, byte[]> image : inlineImages.entrySet()) {
                helper.addInline(image.getKey(),
                        new ByteArrayResource(image.getValue()), "image/png");
            }
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Email delivery failed to={} subject={}", to, subject, e);
        }
    }
}
