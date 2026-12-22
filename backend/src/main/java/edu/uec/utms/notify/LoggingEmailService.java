package edu.uec.utms.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;

/** Dev/default provider: logs emails instead of sending them. */
@Service
@ConditionalOnExpression("'${spring.mail.host:}' == ''")
public class LoggingEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailService.class);

    @Override
    public void send(String to, String subject, String htmlBody) {
        log.info("[EMAIL-LOG] to={} subject={} bodyLength={}", to, subject,
                htmlBody == null ? 0 : htmlBody.length());
    }
}
