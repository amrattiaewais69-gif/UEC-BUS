package edu.uec.utms.notify;

import jakarta.mail.BodyPart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTML mail structure without any SMTP server: the QR mail must be
 * multipart/related with the image attached inline (data: URIs are stripped
 * by Outlook), referenced twice by Content-ID.
 */
class SmtpEmailServiceTest {

    private SmtpEmailService service(JavaMailSender sender) {
        return new SmtpEmailService(sender, "news@uec.edu.eg");
    }

    private MimeMessage sentMessage(JavaMailSender sender) {
        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void htmlMailCarriesInlineImageOnce() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        service(sender).sendWithInline("student@uec.edu.eg", "Subject",
                "<html><body><img src=\"cid:qrCode\"/><img src=\"cid:qrCode\"/></body></html>",
                Map.of("qrCode", new byte[]{(byte) 0x89, 'P', 'N', 'G'}));

        MimeMessage sent = sentMessage(sender);
        sent.saveChanges(); // what the mail transport does on real send
        // Spring nests HTML+inline under multipart/related inside multipart/mixed.
        assertTrue(sent.getContentType().toLowerCase().startsWith("multipart/"));
        MimeMultipart outer = (MimeMultipart) sent.getContent();
        assertEquals(1, outer.getCount());
        MimeMultipart related = (MimeMultipart) outer.getBodyPart(0).getContent();
        assertEquals(2, related.getCount());
        BodyPart html = related.getBodyPart(0);
        assertTrue(html.getContentType().toLowerCase().contains("text/html"));
        BodyPart image = related.getBodyPart(1);
        assertEquals("<qrCode>", image.getHeader("Content-ID")[0]);
        assertTrue(image.getContentType().toLowerCase().startsWith("image/png"));
    }

    @Test
    void plainSendStillDeliversHtml() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        service(sender).send("student@uec.edu.eg", "Subject", "<p>Hi</p>");

        MimeMessage sent = sentMessage(sender);
        sent.saveChanges();
        BodyPart html = innermostTextPart(sent);
        assertTrue(html.getContentType().toLowerCase().contains("text/html"));
        verify(sender).send(any(MimeMessage.class));
    }

    /** Descends nested multiparts (mixed → related) to the single text part. */
    private static BodyPart innermostTextPart(MimeMessage sent) throws Exception {
        Object content = sent.getContent();
        while (content instanceof MimeMultipart multipart && multipart.getCount() == 1) {
            content = multipart.getBodyPart(0).getContent();
            if (!(content instanceof MimeMultipart)) {
                return multipart.getBodyPart(0);
            }
        }
        throw new IllegalStateException("No single text part found");
    }
}
