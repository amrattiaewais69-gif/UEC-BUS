package edu.uec.utms.notify;

import java.util.Map;

/**
 * Email provider abstraction (spec §3/§29). Swap SMTP for any transactional
 * provider without touching business code.
 */
public interface EmailService {

    void send(String to, String subject, String htmlBody);

    /**
     * HTML mail with inline images (referenced as {@code cid:contentId}).
     * Providers without MIME support fall back to plain {@link #send}.
     */
    default void sendWithInline(String to, String subject, String htmlBody,
                                Map<String, byte[]> inlineImages) {
        send(to, subject, htmlBody);
    }
}
